package com.unilink.server.service.buddy;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.unilink.server.common.*;
import com.unilink.server.dto.buddy.BuddyDtos.*;
import com.unilink.server.entity.buddy.BuddyModels.*;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.buddy.BuddyMapper;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

@Service
public class BuddyService {
    private final BuddyMapper mapper;
    private final SchoolMapper schools;
    private final Clock clock;
    private final int confirmDays;
    @Autowired private com.unilink.server.service.activity.AttendanceService attendance;
    @Autowired(required = false) private BuddyMatchingService matching;

    @Autowired
    public BuddyService(BuddyMapper mapper, SchoolMapper schools,
            @Value("${punctuality.confirm-days:7}") int confirmDays) {
        this(mapper, schools, Clock.system(TimeZones.SHANGHAI), confirmDays);
    }

    BuddyService(BuddyMapper mapper, SchoolMapper schools, Clock clock, int confirmDays) {
        if (confirmDays < 1 || confirmDays > 30) { throw new IllegalArgumentException("confirm-days must be 1..30"); }
        this.mapper = mapper;
        this.schools = schools;
        this.clock = clock;
        this.confirmDays = confirmDays;
    }

    private LocalDateTime now() { return LocalDateTime.now(clock); }

    private Long school() {
        UserContext.requireUserId();
        if (!"approved".equals(UserContext.getAuthStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "请先完成校园认证");
        }
        return UserContext.requireSchoolId();
    }

    private Profile student(Long schoolId) {
        Profile profile = mapper.profile(schoolId, UserContext.requireUserId());
        if (profile == null || !"approved".equals(profile.getAuthStatus()) || !"student".equals(profile.getIdentity())) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅本校已认证在校生可发布或加入搭子局");
        }
        return profile;
    }

    private Post requirePost(Post post, boolean admin) {
        if (post == null || (!admin && Boolean.TRUE.equals(post.getHidden()))) {
            throw new BizException(ErrorCode.NOT_FOUND, "搭子局不存在或已下架");
        }
        return post;
    }

    private void open(Post post) {
        if ("cancelled".equals(post.getStatus())) throw new BizException(ErrorCode.BAD_REQUEST,"活动已取消");
        if (!post.getActivityTime().isAfter(now()) || "ended".equals(post.getStatus())) {
            throw new BizException(30301, "活动已经开始，不能再加入或退出");
        }
    }

    private void page(int page, int size) {
        if (page < 1 || page > 10000 || size < 1 || size > 50) {
            throw new BizException(ErrorCode.BAD_REQUEST, "page 需为 1..10000，pageSize 需为 1..50");
        }
    }

    public PageVO<PostVO> list(String mode, String category, int page, int size) {
        Long schoolId = school();
        if (!Set.of("active", "mine", "participating").contains(mode)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "未知列表类型");
        }
        if (category != null && !category.isBlank() && !Set.of("meal","sport","study","carpool","leisure","campus","other").contains(category)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "未知活动类型");
        }
        return listForSchool(schoolId, mode, category, page, size);
    }

    private PageVO<PostVO> listForSchool(Long schoolId, String mode, String category, int page, int size) {
        page(page, size);
        Long userId = UserContext.requireUserId();
        LocalDateTime time = now();
        List<PostVO> items = mapper.posts(schoolId,userId,mode,category,time,(page-1)*size,size)
                .stream().map(p -> toVO(p, false)).toList();
        return new PageVO<>(items,mapper.postCount(schoolId,userId,mode,category,time),page,size);
    }

    public PostVO detail(Long id) { return toVO(requirePost(mapper.post(school(), id), false), true); }

    @Transactional
    public PostVO create(CreateReq req) {
        Long schoolId = school();
        Profile author = student(schoolId);
        LocalDateTime time = now();
        if (!req.activityTime().isAfter(time)) { throw new BizException(ErrorCode.BAD_REQUEST, "活动时间必须晚于当前北京时间"); }
        Post post = new Post();
        post.setSchoolId(schoolId); post.setAuthorId(author.getId()); post.setType("buddy");
        post.setTitle(req.title().trim()); post.setContent(req.content()); post.setCategory(req.category());
        post.setActivityTime(req.activityTime());
        post.setActivityEndTime(req.endTime()==null ? req.activityTime().plusHours(2):req.endTime());
        if(!post.getActivityEndTime().isAfter(post.getActivityTime())) throw new BizException(ErrorCode.BAD_REQUEST,"结束时间必须晚于开始时间"); post.setLocationText(req.locationText().trim());
        int minimumPeople = req.minimumPeople() == null ? 2 : req.minimumPeople();
        if (minimumPeople > req.capacity()) throw new BizException(ErrorCode.BAD_REQUEST,"最少人数不能大于人数上限");
        boolean smartRecruitment = Boolean.TRUE.equals(req.smartRecruitment());
        if (req.activityProject() != null && !req.activityProject().isBlank()) {
            BuddyActivityCatalog.requireProject(req.category(),req.activityProject());
        }
        if (smartRecruitment) {
            BuddyActivityCatalog.requireProject(req.category(),req.activityProject());
            BuddyActivityCatalog.requireKeywords(req.keywords());
        }
        LocalDateTime matchingDeadline = req.matchingDeadline()==null ? req.activityTime():req.matchingDeadline();
        if (smartRecruitment && (!matchingDeadline.isAfter(time) || matchingDeadline.isAfter(req.activityTime()))) {
            throw new BizException(ErrorCode.BAD_REQUEST,"智能招募截止时间须晚于现在且不晚于活动开始时间");
        }
        post.setCapacity(req.capacity()); post.setJoinedCount(1); post.setThreshold(req.threshold() == null ? "" : req.threshold().trim());
        post.setActivityProject(req.activityProject()==null ? null:req.activityProject().trim());
        post.setMinimumPeople(minimumPeople); post.setSmartRecruitment(smartRecruitment);
        post.setMatchingDeadline(matchingDeadline); post.setOrganizerWillingness(true);
        post.setMatchKeywords(BuddyMatchingJson.writeStrings(req.keywords()==null ? List.of():req.keywords().stream().map(String::trim).toList()));
        post.setStatus("recruiting"); post.setHidden(false); post.setVisibilityMode("normal");
        mapper.insert(post);
        mapper.addMember(IdWorker.getId(),schoolId,post.getId(),author.getId(),time);
        if (smartRecruitment && matching != null) matching.refreshSchool(schoolId);
        return toVO(post,true);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PostVO join(Long id) {
        Long schoolId = school();
        Profile user = student(schoolId);
        Post post = requirePost(mapper.lockPost(schoolId,id),false);
        open(post);
        List<Member> members = mapper.members(schoolId,id);
        if (members.stream().anyMatch(m -> m.getUserId().equals(user.getId()))) { return toVO(post,true); }
        if (post.getJoinedCount() >= post.getCapacity()) { throw new BizException(30302, "人数已满"); }
        mapper.addMember(IdWorker.getId(),schoolId,id,user.getId(),now());
        int count = post.getJoinedCount()+1;
        String status = "recruiting";
        mapper.membership(schoolId,id,count,status,now());
        post.setJoinedCount(count); post.setStatus(status);
        return toVO(post,true);
    }

    @Transactional
    public PostVO leave(Long id) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        Post post = requirePost(mapper.lockPost(schoolId,id),false);
        open(post);
        if (post.getAuthorId().equals(userId)) { throw new BizException(30303, "发起人不能退出自己发起的搭子局"); }
        if (mapper.removeMember(schoolId,id,userId) > 0) {
            mapper.recordExit(IdWorker.getId(),schoolId,id,userId,now());mapper.closeResponses(schoolId,id,userId,now());mapper.closeTasks(schoolId,id,userId,now());
            post.setJoinedCount(post.getJoinedCount()-1); post.setStatus("recruiting");
            mapper.membership(schoolId,id,post.getJoinedCount(),post.getStatus(),now());
        }
        return toVO(post,true);
    }

    private PostVO toVO(Post post, boolean detailed) {
        Long schoolId = post.getSchoolId();
        Long me = UserContext.requireUserId();
        Profile author = mapper.profile(schoolId,post.getAuthorId());
        List<Member> members = mapper.members(schoolId,post.getId());
        boolean joined = members.stream().anyMatch(m -> m.getUserId().equals(me));
        LocalDateTime time = now();
        boolean ended = !com.unilink.server.service.activity.ActivityService.end(post).isAfter(time);
        List<Vote> votes = detailed ? mapper.votes(schoolId,post.getId()) : List.of();
        List<MemberVO> memberVOs = detailed ? members.stream().map(m -> {
            Outcome outcome = mapper.outcome(schoolId,post.getId(),m.getUserId());
            String result = outcome == null ? "pending" : outcome.getResult();
            if ("pending".equals(result) && !time.isBefore(com.unilink.server.service.activity.ActivityService.end(post).plusDays(confirmDays))) { result = "abandoned"; }
            String myMark = votes.stream().filter(v -> v.getTargetId().equals(m.getUserId()) && v.getMarkerId().equals(me))
                    .map(Vote::getResult).findFirst().orElse(null);
            boolean canEvaluate = joined && ended && time.isBefore(com.unilink.server.service.activity.ActivityService.end(post).plusDays(confirmDays))
                    && !me.equals(m.getUserId()) && myMark == null && !Set.of("no_show","exempt","abandoned").contains(result);
            return new MemberVO(m.getUserId().toString(),m.getNickname(),m.getUserId().equals(post.getAuthorId()),result,myMark,canEvaluate);
        }).toList() : List.of();
        return new PostVO(post.getId().toString(),post.getTitle(),post.getContent(),post.getCategory(),post.getActivityTime(),
                post.getLocationText(),post.getCapacity(),post.getJoinedCount(),post.getThreshold(),com.unilink.server.service.activity.ActivityService.phase(post,time),
                author == null ? "已注销用户" : author.getNickname(),author == null ? 0 : author.getSuccessCount(),
                author == null ? 0 : author.getNoShowCount(),author != null && score(author)>=10,joined,me.equals(post.getAuthorId()),
                Boolean.TRUE.equals(post.getHidden()),post.getModerationReason(),com.unilink.server.service.activity.ActivityService.end(post).plusDays(confirmDays),com.unilink.server.service.activity.ActivityService.end(post),memberVOs,
                post.getActivityProject(),post.getMinimumPeople()==null ? 2:post.getMinimumPeople(),Boolean.TRUE.equals(post.getSmartRecruitment()),
                post.getMatchingDeadline(),Boolean.TRUE.equals(post.getOrganizerWillingness()),BuddyMatchingJson.readStrings(post.getMatchKeywords()));
    }

    public ProfileVO me() { return profileVO(requireProfile(mapper.profile(school(),UserContext.requireUserId()))); }
    private Profile requireProfile(Profile profile) {
        if (profile == null) { throw new BizException(ErrorCode.NOT_FOUND, "本校用户不存在"); }
        return profile;
    }
    private int score(Profile profile) { return Math.max(0,profile.getSuccessCount()-profile.getNoShowCount()); }
    private String month() { return YearMonth.from(now()).toString(); }
    private ProfileVO profileVO(Profile p) {
        boolean available = !month().equals(p.getExemptMonth()) || !Boolean.TRUE.equals(p.getExemptUsed());
        return new ProfileVO(p.getId().toString(),p.getNickname(),p.getSuccessCount(),p.getNoShowCount(),score(p),available,month());
    }

    @Transactional
    public OutcomeVO mark(Long postId, MarkReq req) {
        return attendance.mark(postId,req);
    }

    private OutcomeVO outcomeVO(Outcome r) {
        return new OutcomeVO(r.getId().toString(),r.getPostId().toString(),r.getUserId().toString(),r.getNickname(),r.getTitle(),r.getResult(),r.getCreatedAt(),r.getUpdatedAt());
    }

    public List<NoticeVO> notices() {
        return mapper.notices(school(),UserContext.requireUserId()).stream()
                .map(n -> new NoticeVO(n.getId().toString(),n.getMessage(),n.getCreatedAt())).toList();
    }

    @Transactional
    public void readNotice(Long id) { mapper.readNotice(school(),UserContext.requireUserId(),id,now()); }

    private void adminSchool(Long schoolId) {
        if (!"admin".equals(UserContext.getRole())) { throw new BizException(ErrorCode.FORBIDDEN); }
        if (schoolId == null || schools.selectById(schoolId) == null) { throw new BizException(ErrorCode.BAD_REQUEST,"请选择有效学校"); }
    }

    public PageVO<PostVO> adminPosts(Long schoolId, int page, int size) {
        adminSchool(schoolId); return listForSchool(schoolId,"admin",null,page,size);
    }
    public PostVO adminDetail(Long schoolId, Long id) {
        adminSchool(schoolId); return toVO(requirePost(mapper.post(schoolId,id),true),true);
    }
    @Transactional
    public PostVO moderate(Long id, ModerateReq req) {
        adminSchool(req.schoolId());
        Post post = requirePost(mapper.lockPost(req.schoolId(),id),true);
        mapper.moderate(req.schoolId(),id,req.hidden(),req.reason().trim(),now());
        post.setHidden(req.hidden()); post.setModerationReason(req.reason().trim());
        return toVO(post,true);
    }
    public PageVO<ProfileVO> adminProfiles(Long schoolId,int page,int size) {
        adminSchool(schoolId); page(page,size);
        return new PageVO<>(mapper.profiles(schoolId,(page-1)*size,size).stream().map(this::profileVO).toList(),mapper.profileCount(schoolId),page,size);
    }
    public PageVO<OutcomeVO> adminOutcomes(Long schoolId,int page,int size) {
        adminSchool(schoolId); page(page,size);
        return new PageVO<>(mapper.outcomes(schoolId,(page-1)*size,size).stream().map(this::outcomeVO).toList(),mapper.outcomeCount(schoolId),page,size);
    }
    public List<VoteVO> adminVotes(Long schoolId,Long postId) {
        adminSchool(schoolId); requirePost(mapper.post(schoolId,postId),true);
        return mapper.auditVotes(schoolId,postId).stream().map(v -> new VoteVO(v.getTargetId().toString(),v.getTargetNickname(),
                v.getMarkerId().toString(),v.getMarkerNickname(),v.getResult(),v.getCreatedAt())).toList();
    }
}
