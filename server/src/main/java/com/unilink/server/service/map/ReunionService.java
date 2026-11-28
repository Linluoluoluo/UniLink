package com.unilink.server.service.map;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.unilink.server.common.*;
import com.unilink.server.dto.map.MapDtos.*;
import com.unilink.server.entity.buddy.BuddyModels.Post;
import com.unilink.server.entity.map.MapModels.Member;
import com.unilink.server.entity.map.MapModels.Profile;
import com.unilink.server.map.MapErrorCode;
import com.unilink.server.mapper.map.MapMapper;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReunionService {
    private final MapMapper mapper;
    private final Clock clock;

    @Autowired
    public ReunionService(MapMapper mapper) { this(mapper, Clock.system(TimeZones.SHANGHAI)); }

    ReunionService(MapMapper mapper, Clock clock) {
        this.mapper = mapper;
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

    private Profile alumni(Long schoolId) {
        Profile profile = mapper.profile(schoolId, UserContext.requireUserId());
        if (profile == null || !"approved".equals(profile.getAuthStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "请先完成校园认证");
        }
        if (!"alumni".equals(profile.getIdentity())) {
            throw new BizException(MapErrorCode.ALUMNI_ONLY);
        }
        return profile;
    }

    private Post requirePost(Post post) {
        if (post == null || Boolean.TRUE.equals(post.getHidden())) {
            throw new BizException(MapErrorCode.POST_NOT_FOUND);
        }
        return post;
    }

    private void open(Post post) {
        if("cancelled".equals(post.getStatus())) throw new BizException(MapErrorCode.REUNION_CLOSED);
        if (!post.getActivityTime().isAfter(now()) || "ended".equals(post.getStatus())) {
            throw new BizException(MapErrorCode.REUNION_CLOSED);
        }
    }

    private void page(int page, int size) {
        if (page < 1 || page > 10000 || size < 1 || size > 50) {
            throw new BizException(ErrorCode.BAD_REQUEST, "page 需为 1..10000，pageSize 需为 1..50");
        }
    }

    @Transactional
    public ReunionPostVO create(ReunionCreateReq req) {
        Long schoolId = school();
        Profile author = alumni(schoolId);
        LocalDateTime time = now();
        if (!req.activityTime().isAfter(time)) { throw new BizException(ErrorCode.BAD_REQUEST, "活动时间必须晚于当前北京时间"); }
        Post post = new Post();
        post.setSchoolId(schoolId); post.setAuthorId(author.getId()); post.setType("reunion");
        post.setTitle(req.title().trim()); post.setContent(req.content());
        post.setActivityTime(req.activityTime());
        post.setActivityEndTime(req.endTime()==null ? req.activityTime().plusHours(2):req.endTime());
        if(!post.getActivityEndTime().isAfter(post.getActivityTime())) throw new BizException(ErrorCode.BAD_REQUEST,"结束时间必须晚于开始时间"); post.setLocationText(req.locationText().trim());
        post.setCapacity(req.capacity()); post.setJoinedCount(1);
        post.setStatus("recruiting"); post.setHidden(false); post.setVisibilityMode("normal");
        post.setAllowStudent(Boolean.TRUE.equals(req.allowStudent()));
        mapper.insert(post);
        mapper.addMember(IdWorker.getId(), schoolId, post.getId(), author.getId(), time);
        return toVO(post, true);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ReunionPostVO join(Long id) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        Post post = requirePost(mapper.lockReunion(schoolId, id));
        open(post);
        List<Member> members = mapper.members(schoolId, id);
        if (members.stream().anyMatch(m -> m.getUserId().equals(userId))) { return toVO(post, true); }
        if (post.getJoinedCount() >= post.getCapacity()) { throw new BizException(MapErrorCode.REUNION_FULL); }
        Profile user = mapper.profile(schoolId, userId);
        if (user == null || !"approved".equals(user.getAuthStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "请先完成校园认证");
        }
        if ("student".equals(user.getIdentity()) && !Boolean.TRUE.equals(post.getAllowStudent())) {
            throw new BizException(MapErrorCode.STUDENT_NOT_ALLOWED);
        }
        mapper.addMember(IdWorker.getId(), schoolId, id, userId, now());
        int count = post.getJoinedCount() + 1;
        String status = "recruiting";
        mapper.membership(schoolId, id, count, status, now());
        post.setJoinedCount(count); post.setStatus(status);
        return toVO(post, true);
    }

    @Transactional
    public ReunionPostVO leave(Long id) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        Post post = requirePost(mapper.lockReunion(schoolId, id));
        open(post);
        if (post.getAuthorId().equals(userId)) { throw new BizException(MapErrorCode.ORGANIZER_CANNOT_LEAVE); }
        if (mapper.removeMember(schoolId, id, userId) > 0) {
            mapper.recordExit(IdWorker.getId(),schoolId,id,userId,now());mapper.closeResponses(schoolId,id,userId,now());mapper.closeTasks(schoolId,id,userId,now());
            post.setJoinedCount(post.getJoinedCount() - 1); post.setStatus("recruiting");
            mapper.membership(schoolId, id, post.getJoinedCount(), post.getStatus(), now());
        }
        return toVO(post, true);
    }

    public PageVO<ReunionPostVO> list(String mode, int page, int size) {
        Long schoolId = school();
        if (!Set.of("active", "mine", "participating").contains(mode)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "未知列表类型");
        }
        page(page, size);
        Long userId = UserContext.requireUserId();
        List<ReunionPostVO> items = mapper.reunions(schoolId, userId, mode, now(), (page - 1) * size, size)
                .stream().map(p -> toVO(p, false)).toList();
        return new PageVO<>(items, mapper.reunionCount(schoolId, userId, mode, now()), page, size);
    }

    public ReunionPostVO detail(Long id) {
        return toVO(requirePost(mapper.reunion(school(), id)), true);
    }

    private ReunionPostVO toVO(Post post, boolean detailed) {
        Long schoolId = post.getSchoolId();
        Long me = UserContext.requireUserId();
        Profile author = mapper.profile(schoolId, post.getAuthorId());
        List<Member> members = detailed ? mapper.members(schoolId, post.getId()) : List.of();
        boolean joined = members.stream().anyMatch(m -> m.getUserId().equals(me));
        boolean ended = !post.getActivityTime().isAfter(now());
        List<ReunionMemberVO> memberVOs = detailed ? members.stream()
                .map(m -> new ReunionMemberVO(m.getUserId().toString(), m.getNickname())).toList() : List.of();
        return new ReunionPostVO(post.getId().toString(), post.getTitle(), post.getContent(), post.getActivityTime(),
                post.getLocationText(), post.getCapacity(), post.getJoinedCount(),
                Boolean.TRUE.equals(post.getAllowStudent()), com.unilink.server.service.activity.ActivityService.phase(post,now()),
                joined, me.equals(post.getAuthorId()),
                author == null ? "已注销用户" : author.getNickname(), com.unilink.server.service.activity.ActivityService.end(post), memberVOs);
    }
}
