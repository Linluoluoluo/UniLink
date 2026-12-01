package com.unilink.server.service.team;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unilink.server.common.*;
import com.unilink.server.dto.team.TeamDtos.*;
import com.unilink.server.entity.team.TeamModels.*;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.team.TeamMapper;
import com.unilink.server.team.TeamErrorCode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TeamService {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final TeamMapper mapper;
    private final SchoolMapper schools;
    private final Clock clock;
    private final TeamMatchingPlanner matchingPlanner;
    @Autowired private com.unilink.server.service.activity.ActivityService workflows;
    @Autowired(required = false) private com.unilink.server.service.UserModerationService moderation;

    @Autowired
    public TeamService(TeamMapper mapper, SchoolMapper schools, TeamMatchingPlanner matchingPlanner) {
        this(mapper, schools, Clock.system(TimeZones.SHANGHAI), matchingPlanner);
    }

    TeamService(TeamMapper mapper, SchoolMapper schools, Clock clock) {
        this(mapper, schools, clock, null);
    }

    TeamService(TeamMapper mapper, SchoolMapper schools, Clock clock, TeamMatchingPlanner matchingPlanner) {
        this.mapper = mapper;
        this.schools = schools;
        this.clock = clock;
        this.matchingPlanner = matchingPlanner;
    }

    private LocalDateTime now() { return LocalDateTime.now(clock); }

    private long schoolId() {
        UserContext.requireUserId();
        if (!"approved".equals(UserContext.getAuthStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "请先完成校园认证");
        }
        return UserContext.requireSchoolId();
    }

    /** 决策 2：发帖与加入增加校友身份校验，校友返回 403。 */
    private long studentId(long schoolId) {
        long userId = UserContext.requireUserId();
        String identity = mapper.identityOf(schoolId, userId);
        if (identity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "本校用户不存在");
        }
        if ("alumni".equals(identity)) {
            throw new BizException(ErrorCode.FORBIDDEN, "校友身份无法发起或加入队伍");
        }
        return userId;
    }

    // ---- 个人技能标签与资料 ----

    public List<SkillTagVO> skillTags() {
        long schoolId = schoolId();
        return mapper.skillTags(schoolId).stream()
                .map(t -> new SkillTagVO(t.getId().toString(), t.getName(), Boolean.TRUE.equals(t.getPreset())))
                .toList();
    }

    @Transactional
    public SkillTagVO createSkillTag(NameReq req) {
        long schoolId = schoolId();
        String name = req.name() == null ? "" : req.name().trim();
        if (name.isEmpty() || name.length() > 16) {
            throw new BizException(TeamErrorCode.TAG_NAME);
        }
        if (mapper.skillTagByName(schoolId, name) != null) {
            throw new BizException(TeamErrorCode.TAG_EXISTS);
        }
        SkillTag tag = new SkillTag();
        tag.setId(IdWorker.getId());
        tag.setSchoolId(schoolId);
        tag.setName(name);
        tag.setPreset(false);
        mapper.insertSkillTag(tag, now());
        return new SkillTagVO(tag.getId().toString(), name, false);
    }

    public ProfileVO myProfile() {
        long schoolId = schoolId();
        Profile profile = mapper.profile(schoolId, UserContext.requireUserId());
        return profile == null
                ? new ProfileVO(Long.toString(UserContext.requireUserId()), List.of(), 0, "")
                : toProfileVO(profile);
    }

    @Transactional
    public ProfileVO saveProfile(SaveProfileReq req) {
        long schoolId = schoolId();
        long userId = UserContext.requireUserId();
        String skillTags = tagNamesToJson(schoolId, req.skillTags());
        LocalDateTime time = now();
        Profile profile = mapper.profile(schoolId, userId);
        boolean insert = profile == null;
        if (insert) {
            profile = new Profile();
            profile.setUserId(userId);
            profile.setSchoolId(schoolId);
        }
        profile.setSkillTags(skillTags);
        profile.setWeeklyHours(req.weeklyHours());
        profile.setTargetEvent(req.targetEvent().trim());
        if (insert) {
            mapper.insertProfile(profile, time);
        } else {
            mapper.updateProfile(profile, time);
        }
        return toProfileVO(profile);
    }

    private ProfileVO toProfileVO(Profile profile) {
        return new ProfileVO(profile.getUserId().toString(), fromJson(profile.getSkillTags()),
                profile.getWeeklyHours() == null ? 0 : profile.getWeeklyHours(),
                profile.getTargetEvent() == null ? "" : profile.getTargetEvent());
    }

    /** 校验技能标签名均存在于本校标签库，返回 JSON 数组。 */
    private String tagNamesToJson(long schoolId, List<String> names) {
        List<String> cleaned = names.stream().filter(Objects::nonNull).map(String::trim)
                .filter(n -> !n.isEmpty()).distinct().toList();
        if (cleaned.isEmpty()) {
            throw new BizException(TeamErrorCode.TAGS_REQUIRED);
        }
        Set<String> known = mapper.skillTags(schoolId).stream().map(SkillTag::getName)
                .collect(Collectors.toSet());
        if (!known.containsAll(cleaned)) {
            throw new BizException(TeamErrorCode.UNKNOWN_TAG);
        }
        return toJson(cleaned);
    }

    private static String toJson(List<String> values) {
        try {
            return JSON.writeValueAsString(values);
        } catch (Exception e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "标签序列化失败");
        }
    }

    private static List<String> fromJson(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return JSON.readValue(json, new TypeReference<List<String>>() { });
        } catch (Exception e) {
            return List.of();
        }
    }

    // ---- 赛事（预置 + 自定义） ----

    public List<CompetitionVO> competitions() {
        long schoolId = schoolId();
        return mapper.competitions(schoolId).stream()
                .map(c -> new CompetitionVO(c.getId().toString(), c.getName(), Boolean.TRUE.equals(c.getCustom()), c.getCategory()))
                .toList();
    }

    @Transactional
    public CompetitionVO createCompetition(CompetitionReq req) {
        long schoolId = schoolId();
        String category = req.category() == null ? "competition" : req.category();
        String name = req.name() == null ? "" : req.name().trim();
        if (name.isEmpty() || name.length() > 64) {
            throw new BizException(ErrorCode.BAD_REQUEST, "赛事名称需为 1 到 64 个字");
        }
        if (mapper.competitions(schoolId).stream().anyMatch(c -> c.getName().equals(name))) {
            throw new BizException(TeamErrorCode.COMPETITION_EXISTS);
        }
        Competition competition = new Competition();
        competition.setId(IdWorker.getId());
        competition.setSchoolId(schoolId);
        competition.setName(name);
        competition.setCustom(true);
        competition.setCategory(category);
        mapper.insertCompetition(competition, now());
        return new CompetitionVO(competition.getId().toString(), name, true, category);
    }

    // ---- 队伍浏览 ----

    public PageVO<TeamVO> list(String mode, Long competitionId, String category, int page, int size) {
        long schoolId = schoolId();
        if (!Set.of("recruiting", "mine", "joined").contains(mode)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "未知列表类型");
        }
        category = category(category);
        page(page, size);
        long userId = UserContext.requireUserId();
        List<TeamRow> rows = mapper.teams(schoolId, userId, mode, competitionId, category, (page - 1) * size, size);
        return new PageVO<>(rows.stream().map(row -> toVO(schoolId, row, false)).toList(),
                mapper.teamCount(schoolId, userId, mode, competitionId, category), page, size);
    }

    public TeamVO detail(Long id) {
        long schoolId = schoolId();
        return toVO(schoolId, requireVisible(schoolId, id), true);
    }

    // ---- 队长发帖（建队） ----

    @Transactional
    public TeamVO create(CreateTeamReq req) {
        long schoolId = schoolId();
        long userId = studentId(schoolId);
        if (moderation != null) { moderation.requireCanSpeak(userId); }
        String name = req.name() == null ? "" : req.name().trim();
        if (name.isEmpty() || name.length() > 40) {
            throw new BizException(TeamErrorCode.NAME);
        }
        String intro = req.intro() == null ? null : req.intro().trim();
        if (intro != null && intro.length() > 500) {
            throw new BizException(TeamErrorCode.INTRO);
        }
        if (mapper.competition(schoolId, req.competitionId()) == null) {
            throw new BizException(TeamErrorCode.UNKNOWN_COMPETITION);
        }
        if (req.gaps() == null || req.gaps().isEmpty()) {
            throw new BizException(TeamErrorCode.GAPS);
        }
        for (GapReq gap : req.gaps()) {
            if (mapper.skillTag(schoolId, gap.skillTagId()) == null) {
                throw new BizException(TeamErrorCode.UNKNOWN_TAG);
            }
        }
        LocalDateTime time = now();
        long teamId = IdWorker.getId();
        mapper.insertTeam(teamId, schoolId, userId, req.competitionId(), name, intro, time);
        mapper.expectations(schoolId,teamId,req.weeklyHours(),req.durationWeeks(),req.recruitDeadline(),time);
        if(req.recruitDeadline()!=null && !req.recruitDeadline().isAfter(time)) throw new BizException(ErrorCode.BAD_REQUEST,"招募截止须晚于现在");
        mapper.insertMember(IdWorker.getId(), schoolId, teamId, userId, true, null, time);
        for (GapReq gap : req.gaps()) {
            mapper.insertGap(IdWorker.getId(), schoolId, teamId, gap.skillTagId(), gap.count(),
                    gap.note() == null ? null : gap.note().trim(), time);
        }
        return toVO(schoolId, requireRow(schoolId, teamId), true);
    }

    // ---- 退出 / 解散 ----

    /** 成员退出：回补其占用的缺口；若队伍因缺员曾关闭则重新开放。队长不能退出。 */
    @Transactional
    public void leave(Long id) {
        long schoolId = schoolId();
        long userId = UserContext.requireUserId();
        TeamRow team = lockVisible(schoolId, id);
        if (team.getOwnerId() == userId) {
            throw new BizException(TeamErrorCode.OWNER_LEAVE);
        }
        Member member = mapper.member(schoolId, id, userId);
        if (member == null) {
            throw new BizException(TeamErrorCode.NOT_MEMBER);
        }
        mapper.removeMember(schoolId, id, userId);
        LocalDateTime time = now();
        if (member.getGapId() != null) {
            mapper.unfillGap(schoolId, member.getGapId(), time);
            if (!"recruiting".equals(team.getStatus()) && mapper.openSlots(schoolId, id) > 0) {
                mapper.reopenTeam(schoolId, id, time);
            }
        }
    }

    // ---- 申请与审批 ----

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void apply(Long id, ApplyReq req) {
        long schoolId = schoolId();
        long userId = studentId(schoolId);
        TeamRow team = lockVisible(schoolId, id);
        if (!"recruiting".equals(team.getStatus())) {
            throw new BizException(TeamErrorCode.CLOSED);
        }
        if(team.getRecruitDeadline()!=null && !team.getRecruitDeadline().isAfter(now())) throw new BizException(TeamErrorCode.CLOSED);
        Gap selected=mapper.gap(schoolId,id,req.gapId());
        if(selected==null) throw new BizException(ErrorCode.BAD_REQUEST,"请选择本队具体岗位");
        if(req.availability()==null || req.availability().isBlank()) throw new BizException(ErrorCode.BAD_REQUEST,"请说明空闲时间");
        Member current=mapper.member(schoolId,id,userId);
        if(current!=null && (Boolean.TRUE.equals(current.getOwner()) || Objects.equals(current.getGapId(),req.gapId()))) throw new BizException(TeamErrorCode.ALREADY_MEMBER);
        Application previous=mapper.application(schoolId,id,userId);
        if(previous!=null && Set.of("pending","invited").contains(previous.getStatus())) throw new BizException(TeamErrorCode.DUPLICATE);
        if(selected.getFilled()+Objects.requireNonNullElse(selected.getReserved(),0)>=selected.getCount()) throw new BizException(TeamErrorCode.CLOSED);
        String statement = req.statement() == null ? null : req.statement().trim();
        if (statement != null && statement.isEmpty()) {
            statement = null;
        }
        List<String> tags = req.skillTags().stream().filter(Objects::nonNull).map(String::trim)
                .filter(t -> !t.isEmpty()).distinct().toList();
        if (tags.isEmpty()) {
            throw new BizException(TeamErrorCode.TAGS_REQUIRED);
        }
        Set<String> known = mapper.skillTags(schoolId).stream().map(SkillTag::getName)
                .collect(Collectors.toSet());
        if (!known.containsAll(tags)) {
            throw new BizException(TeamErrorCode.UNKNOWN_TAG);
        }
        mapper.submitApplication(IdWorker.getId(), schoolId, id, userId, toJson(tags), statement,req.gapId(),req.availability().trim(),req.portfolioUrl(),now());
        if(workflows!=null) workflows.notice(schoolId,team.getOwnerId(),"application",id,team.getName(),"有新的岗位申请，请前往队伍审批");
    }

    /** 队长审批：通过即入队并按申请技能优先补缺口；缺口补满自动关闭队伍。 */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ApplicationVO decide(Long id, Long applicantId, DecideReq req) {
        long schoolId = schoolId();
        long ownerId = UserContext.requireUserId();
        TeamRow team = lockVisible(schoolId, id);
        if (team.getOwnerId() != ownerId) {
            throw new BizException(TeamErrorCode.NOT_OWNER);
        }
        Application application = mapper.application(schoolId, id, applicantId);
        if (application == null || !"pending".equals(application.getStatus())) {
            throw new BizException(TeamErrorCode.DECIDED);
        }
        boolean accepted="accept".equals(req.action());
        LocalDateTime time=now();
        if(accepted) {
            if(!"recruiting".equals(team.getStatus()) || (team.getRecruitDeadline()!=null && !team.getRecruitDeadline().isAfter(time))) throw new BizException(TeamErrorCode.CLOSED);
            Gap gap=mapper.gap(schoolId,id,application.getGapId());
            if(gap==null || mapper.reserve(schoolId,gap.getId(),time)!=1) throw new BizException(TeamErrorCode.CLOSED);
            LocalDateTime deadline=req.confirmDeadline()==null ? time.plusHours(48):req.confirmDeadline();
            if(!deadline.isAfter(time)) throw new BizException(ErrorCode.BAD_REQUEST,"确认期限须晚于现在");
            mapper.invite(schoolId,id,applicantId,deadline,ownerId,time);
            if(workflows!=null) workflows.notice(schoolId,applicantId,"invitation",application.getId(),team.getName(),"收到岗位邀请，请在 "+deadline+" 前确认");
        } else mapper.decideApplication(schoolId,id,applicantId,"rejected",ownerId,time);
        if(workflows!=null) workflows.audit(schoolId,"team-decision",application.getId(),accepted?"发出岗位邀请":"拒绝申请","pending",accepted?"invited":"rejected");
        // 队长的「有新的岗位申请」待办按队伍合并为一条；全部审完后才算处理完成。
        if(workflows!=null && mapper.applications(schoolId,id,"pending").isEmpty()) workflows.finishNotice(schoolId,ownerId,"application",id);
        return toApplicationVO(Objects.requireNonNull(mapper.application(schoolId, id, applicantId)));
    }

    /** 队长视角：待审批申请列表（以技能卡片展示）。 */
    public List<ApplicationVO> applications(Long id) {
        long schoolId = schoolId();
        long ownerId = UserContext.requireUserId();
        TeamRow team = requireVisible(schoolId, id);
        if (team.getOwnerId() != ownerId) {
            throw new BizException(TeamErrorCode.NOT_OWNER);
        }
        return mapper.applications(schoolId, id, "pending").stream().map(this::toApplicationVO).toList();
    }

    /** 我的申请记录。 */
    public List<ApplicationVO> myApplications() {
        long schoolId = schoolId();
        return mapper.applicationsForUser(schoolId, UserContext.requireUserId())
                .stream().map(this::toApplicationVO).toList();
    }

    private ApplicationVO toApplicationVO(Application application) {
        return new ApplicationVO(application.getId().toString(), application.getTeamId().toString(),
                application.getUserId().toString(), application.getNickname(),
                fromJson(application.getSkillTags()), application.getStatement(),
                application.getStatus(), application.getCreatedAt(),application.getGapId()==null?null:application.getGapId().toString(),application.getAvailability(),application.getPortfolioUrl(),application.getConfirmDeadline(),application.getCloseReason());
    }

    // ---- 加分项：反向匹配「这 N 个队缺你」 ----

    /** 按技能缺口匹配竞赛 / 科研队伍；目标赛事或科研方向一致的排在前面。 */
    public List<MatchingVO> matching() {
        return matching(null);
    }

    public List<MatchingVO> matching(String category) {
        long schoolId = schoolId();
        long userId = UserContext.requireUserId();
        String normalizedCategory = category(category);
        Profile profile = mapper.profile(schoolId, userId);
        if (profile == null || fromJson(profile.getSkillTags()).isEmpty()) {
            throw new BizException(TeamErrorCode.PROFILE);
        }
        if (matchingPlanner != null) {
            var modelResult = matchingPlanner.recommend(schoolId, userId, profile,
                    fromJson(profile.getSkillTags()), normalizedCategory, now());
            if (modelResult.isPresent()) {
                return modelResult.get();
            }
        }
        return mapper.matchingTeams(schoolId, userId, normalizedCategory, 10).stream()
                .map(c -> new MatchingVO(c.getTeamId().toString(), c.getTeamName(), c.getCompetitionName(), c.getCategory(),
                        c.getMatches() == null ? 0 : c.getMatches(),
                        c.getMissingTags() == null || c.getMissingTags().isBlank()
                                ? List.of() : List.of(c.getMissingTags().split(","))))
                .toList();
    }

    public MatchingStatusVO matchingStatus() {
        if (!"admin".equals(UserContext.getRole())) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
        return matchingPlanner == null
                ? new MatchingStatusVO(false, false, null, "未配置匹配器")
                : matchingPlanner.status();
    }

    // ---- 通用 ----

    private static String category(String category) {
        if (category == null || category.isBlank()) {
            return null;
        }
        if (!Set.of("competition", "research").contains(category)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "未知组队类型");
        }
        return category;
    }

    private TeamRow requireRow(long schoolId, Long id) {
        TeamRow row = mapper.team(schoolId, id);
        if (row == null) {
            throw new BizException(TeamErrorCode.NOT_FOUND);
        }
        return row;
    }

    private TeamRow requireVisible(long schoolId, Long id) {
        TeamRow row = requireRow(schoolId, id);
        if (Boolean.TRUE.equals(row.getHidden())) {
            throw new BizException(TeamErrorCode.NOT_FOUND);
        }
        return row;
    }

    private TeamRow lockVisible(long schoolId, Long id) {
        TeamRow row = mapper.lockTeam(schoolId, id);
        if (row == null || Boolean.TRUE.equals(row.getHidden())) {
            throw new BizException(TeamErrorCode.NOT_FOUND);
        }
        return row;
    }

    private TeamVO toVO(long schoolId, TeamRow row, boolean detailed) {
        long me = UserContext.requireUserId();
        boolean joined = mapper.memberExists(schoolId, row.getId(), me) > 0;
        List<GapVO> gaps = gapVOs(schoolId, row.getId());
        List<MemberVO> members = detailed ? memberVOs(schoolId, row.getId()) : List.of();
        return new TeamVO(row.getId().toString(), row.getCompetitionId().toString(),
                row.getCompetitionName(), row.getCompetitionCategory(), row.getName(), row.getIntro(), row.getStatus(),
                joined, row.getOwnerId() == me, Boolean.TRUE.equals(row.getHidden()),
                row.getModerationReason(),
                row.getMemberCount() == null ? 0 : row.getMemberCount(),
                row.getOpenSlots() == null ? 0 : row.getOpenSlots(), gaps, members,row.getWeeklyHours(),row.getDurationWeeks(),row.getRecruitDeadline());
    }

    private List<GapVO> gapVOs(long schoolId, Long teamId) {
        return mapper.gaps(schoolId, teamId).stream()
                .map(g -> new GapVO(g.getId().toString(), g.getSkillTagId().toString(), g.getTagName(),
                        g.getCount(), g.getFilled(), g.getNote(), Objects.requireNonNullElse(g.getReserved(),0)))
                .toList();
    }

    private List<MemberVO> memberVOs(long schoolId, Long teamId) {
        return mapper.members(schoolId, teamId).stream()
                .map(m -> new MemberVO(m.getUserId().toString(), m.getNickname(),
                        Boolean.TRUE.equals(m.getOwner())))
                .toList();
    }

    private void page(int page, int size) {
        if (page < 1 || page > 10000 || size < 1 || size > 50) {
            throw new BizException(ErrorCode.BAD_REQUEST, "page 需为 1..10000，pageSize 需为 1..50");
        }
    }

    // ---- admin ----

    private void adminSchool(Long schoolId) {
        if (!"admin".equals(UserContext.getRole())) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
        if (schoolId == null || schools.selectById(schoolId) == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请选择有效学校");
        }
    }

    public PageVO<TeamVO> adminTeams(Long schoolId, Long competitionId, int page, int size) {
        adminSchool(schoolId);
        page(page, size);
        List<TeamRow> rows = mapper.teams(schoolId, null, "admin", competitionId, null, (page - 1) * size, size);
        return new PageVO<>(rows.stream().map(row -> adminVO(schoolId, row)).toList(),
                mapper.teamCount(schoolId, null, "admin", competitionId, null), page, size);
    }

    public TeamVO adminTeam(Long schoolId, Long id) {
        adminSchool(schoolId);
        TeamRow row = requireRow(schoolId, id);
        return adminVO(schoolId, row);
    }

    @Transactional
    public TeamVO moderate(Long id, ModerateReq req) {
        adminSchool(req.schoolId());
        TeamRow row = requireRow(req.schoolId(), id);
        String reason = req.reason().trim();
        mapper.moderate(req.schoolId(), id, req.hidden(), reason, now());
        row.setHidden(req.hidden());
        row.setModerationReason(reason);
        return adminVO(req.schoolId(), row);
    }

    private TeamVO adminVO(long schoolId, TeamRow row) {
        return new TeamVO(row.getId().toString(), row.getCompetitionId().toString(),
                row.getCompetitionName(), row.getCompetitionCategory(), row.getName(), row.getIntro(), row.getStatus(),
                false, false, Boolean.TRUE.equals(row.getHidden()), row.getModerationReason(),
                row.getMemberCount() == null ? 0 : row.getMemberCount(),
                row.getOpenSlots() == null ? 0 : row.getOpenSlots(),
                gapVOs(schoolId, row.getId()), memberVOs(schoolId, row.getId()),row.getWeeklyHours(),row.getDurationWeeks(),row.getRecruitDeadline());
    }
}
