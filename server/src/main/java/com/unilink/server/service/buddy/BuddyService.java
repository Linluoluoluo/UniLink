package com.unilink.server.service.buddy;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.unilink.server.common.*;
import com.unilink.server.dto.buddy.BuddyDtos.*;
import com.unilink.server.entity.activity.ActivityModels.Change;
import com.unilink.server.entity.buddy.BuddyModels.*;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.buddy.BuddyMapper;
import com.unilink.server.service.activity.ActivityService;
import com.unilink.server.service.chat.ChatService;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BuddyService {
    private final BuddyMapper mapper;
    private final SchoolMapper schools;
    private final Clock clock;
    @Autowired(required = false) private ActivityService activities;
    @Autowired(required = false) private ChatService chat;
    @Autowired(required = false) private BuddyMatchingService matching;
    @Autowired(required = false) private com.unilink.server.service.UserModerationService moderation;

    @Autowired
    public BuddyService(BuddyMapper mapper, SchoolMapper schools) {
        this(mapper, schools, Clock.system(TimeZones.SHANGHAI));
    }

    BuddyService(BuddyMapper mapper, SchoolMapper schools, Clock clock) {
        this.mapper = mapper;
        this.schools = schools;
        this.clock = clock;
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
            throw new BizException(ErrorCode.FORBIDDEN, "仅本校已认证在校生可发布或加入同伴邀约");
        }
        return profile;
    }

    private Profile requireProfile(Profile profile) {
        if (profile == null) { throw new BizException(ErrorCode.NOT_FOUND, "本校用户不存在"); }
        return profile;
    }

    private Post requirePost(Post post, boolean admin) {
        if (post == null || (!admin && Boolean.TRUE.equals(post.getHidden()))) {
            throw new BizException(ErrorCode.NOT_FOUND, "同伴邀约不存在或已下架");
        }
        return post;
    }

    private void open(Post post, LocalDateTime time) {
        if ("cancelled".equals(post.getStatus())) throw new BizException(ErrorCode.BAD_REQUEST, "活动已取消");
        if (!post.getActivityTime().isAfter(time) || "ended".equals(post.getStatus())) {
            throw new BizException(30301, "活动已经开始，不能再加入或退出");
        }
    }

    private boolean withinTwoHours(Post post, LocalDateTime time) {
        return !post.getActivityTime().isAfter(time.plusHours(2));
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
        if (moderation != null) { moderation.requireCanSpeak(author.getId()); }
        LocalDateTime time = now();
        if (!req.activityTime().isAfter(time)) { throw new BizException(ErrorCode.BAD_REQUEST, "活动时间必须晚于当前北京时间"); }
        Post post = new Post();
        post.setSchoolId(schoolId); post.setAuthorId(author.getId()); post.setType("buddy");
        post.setTitle(req.title().trim()); post.setContent(req.content()); post.setCategory(req.category());
        post.setActivityTime(req.activityTime());
        post.setActivityEndTime(req.endTime()==null ? req.activityTime().plusHours(2):req.endTime());
        if(!post.getActivityEndTime().isAfter(post.getActivityTime())) throw new BizException(ErrorCode.BAD_REQUEST,"结束时间必须晚于开始时间");
        post.setLocationText(req.locationText().trim());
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
        LocalDateTime time = now();
        open(post, time);
        List<Member> members = mapper.members(schoolId,id);
        if (members.stream().anyMatch(m -> m.getUserId().equals(user.getId()))) { return toVO(post,true); }
        if (post.getJoinedCount() >= post.getCapacity()) { throw new BizException(30302, "人数已满"); }
        mapper.addMember(IdWorker.getId(),schoolId,id,user.getId(),time);
        int count = post.getJoinedCount()+1;
        String status = "recruiting";
        mapper.membership(schoolId,id,count,status,time);
        post.setJoinedCount(count); post.setStatus(status);
        return toVO(post,true);
    }

    @Transactional
    public PostVO leave(Long id) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        Post post = requirePost(mapper.lockPost(schoolId,id),false);
        LocalDateTime time = now();
        open(post, time);
        if (post.getAuthorId().equals(userId)) { throw new BizException(30303, "发起人不能退出自己发起的邀约"); }
        List<Member> members = mapper.members(schoolId, id);
        if (members.stream().noneMatch(m -> m.getUserId().equals(userId))) {
            return toVO(post, true);
        }
        if (withinTwoHours(post, time)) {
            throw new BizException(30304, "距离活动开始不足 2 小时，请填写理由发送给发起人确认后再退出");
        }
        if (mapper.removeMember(schoolId,id,userId) > 0) {
            mapper.recordExit(IdWorker.getId(),schoolId,id,userId,time);
            mapper.closeResponses(schoolId,id,userId,time);
            mapper.closeTasks(schoolId,id,userId,time);
            post.setJoinedCount(Math.max(1, post.getJoinedCount()-1));
            post.setStatus("recruiting");
            mapper.membership(schoolId,id,post.getJoinedCount(),post.getStatus(),time);
        }
        return toVO(post,true);
    }

    @Transactional
    public PostVO requestLeave(Long id, LeaveReq req) {
        Long schoolId = school();
        Profile user = requireProfile(mapper.profile(schoolId, UserContext.requireUserId()));
        Post post = requirePost(mapper.lockPost(schoolId, id), false);
        LocalDateTime time = now();
        open(post, time);
        if (post.getAuthorId().equals(user.getId())) {
            throw new BizException(30303, "发起人不能退出自己发起的邀约");
        }
        List<Member> members = mapper.members(schoolId, id);
        if (members.stream().noneMatch(m -> m.getUserId().equals(user.getId()))) {
            throw new BizException(ErrorCode.BAD_REQUEST, "你不在该同伴邀约中");
        }
        String cleanReason = req == null || req.reason() == null ? "" : req.reason().trim();
        if (cleanReason.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请填写退出理由");
        }
        if (!withinTwoHours(post, time)) {
            return leave(id);
        }
        if (activities == null) {
            throw new IllegalStateException("ActivityService unavailable");
        }
        activities.requestLeave(post, user.getId(), user.getNickname(), cleanReason, time);
        if (chat != null) {
            String summary = post.getActivityTime().toString().replace('T', ' ').substring(0, 16) + " · " + post.getLocationText();
            String message = "【临期退局申请 · " + post.getTitle() + "】距离开场不足 2 小时，申请退出理由：" + cleanReason;
            chat.sendBuddyLeaveMessage(schoolId, user.getId(), post.getAuthorId(), post.getId(), post.getTitle(), summary, message);
        }
        return toVO(post, true);
    }

    private PostVO toVO(Post post, boolean detailed) {
        Long schoolId = post.getSchoolId();
        Long me = UserContext.requireUserId();
        Profile author = mapper.profile(schoolId,post.getAuthorId());
        List<Member> members = mapper.members(schoolId,post.getId());
        boolean joined = members.stream().anyMatch(m -> m.getUserId().equals(me));
        LocalDateTime time = now();
        String phase = ActivityService.phase(post, time);
        List<MemberVO> memberVOs = detailed ? members.stream()
                .map(m -> new MemberVO(m.getUserId().toString(), m.getNickname(), m.getUserId().equals(post.getAuthorId())))
                .toList() : List.of();
        List<LeaveRequestVO> leaveRequests = List.of();
        if (detailed && activities != null && "recruiting".equals(phase)) {
            boolean canReviewAll = me.equals(post.getAuthorId()) || "admin".equals(UserContext.getRole());
            leaveRequests = activities.pendingLeaveRequests(schoolId, post.getId()).stream()
                    .filter(c -> canReviewAll || me.equals(c.getCreatedBy()))
                    .map(this::toLeaveRequestVO)
                    .toList();
        }
        return new PostVO(post.getId().toString(),post.getTitle(),post.getContent(),post.getCategory(),post.getActivityTime(),
                post.getLocationText(),post.getCapacity(),post.getJoinedCount(),post.getThreshold(),phase,
                author == null ? "已注销用户" : author.getNickname(),joined,me.equals(post.getAuthorId()),
                Boolean.TRUE.equals(post.getHidden()),post.getModerationReason(),ActivityService.end(post),memberVOs,leaveRequests,
                post.getActivityProject(),post.getMinimumPeople()==null ? 2:post.getMinimumPeople(),Boolean.TRUE.equals(post.getSmartRecruitment()),
                post.getMatchingDeadline(),Boolean.TRUE.equals(post.getOrganizerWillingness()),BuddyMatchingJson.readStrings(post.getMatchKeywords()));
    }

    private LeaveRequestVO toLeaveRequestVO(Change c) {
        return new LeaveRequestVO(
                c.getId().toString(),
                c.getCreatedBy() == null ? "" : c.getCreatedBy().toString(),
                c.getApplicantNickname() == null ? "同学" : c.getApplicantNickname(),
                c.getReason() == null ? "" : c.getReason(),
                c.getCreatedAt(),
                c.getDeadline(),
                c.getState());
    }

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
}
