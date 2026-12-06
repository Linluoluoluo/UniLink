package com.unilink.server.service.buddy;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.unilink.server.common.BizException;
import com.unilink.server.common.ErrorCode;
import com.unilink.server.common.TimeZones;
import com.unilink.server.common.UserContext;
import com.unilink.server.dto.buddy.BuddyDtos.PageVO;
import com.unilink.server.dto.buddy.BuddyMatchingDtos.ActivityOptionVO;
import com.unilink.server.dto.buddy.BuddyMatchingDtos.CandidateAdminVO;
import com.unilink.server.dto.buddy.BuddyMatchingDtos.CandidateDecisionReq;
import com.unilink.server.dto.buddy.BuddyMatchingDtos.CandidateGroupVO;
import com.unilink.server.dto.buddy.BuddyMatchingDtos.CandidateMemberVO;
import com.unilink.server.dto.buddy.BuddyMatchingDtos.IntentReq;
import com.unilink.server.dto.buddy.BuddyMatchingDtos.IntentVO;
import com.unilink.server.dto.buddy.BuddyMatchingDtos.MatchingPolicyStatusVO;
import com.unilink.server.dto.buddy.BuddyMatchingDtos.TimeWindowVO;
import com.unilink.server.entity.buddy.BuddyMatchingModels.CandidateAdminRow;
import com.unilink.server.entity.buddy.BuddyMatchingModels.CandidateGroup;
import com.unilink.server.entity.buddy.BuddyMatchingModels.CandidateMember;
import com.unilink.server.entity.buddy.BuddyMatchingModels.Intent;
import com.unilink.server.entity.buddy.BuddyModels.Post;
import com.unilink.server.entity.buddy.BuddyModels.Profile;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.buddy.BuddyMapper;
import com.unilink.server.mapper.buddy.BuddyMatchingMapper;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.CandidateProposal;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.MatchingEntity;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.TimeWindow;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BuddyMatchingService {
    private static final int MAX_ACTIVE_MATCHING_ENTITIES = 128;
    private static final Comparator<MatchingEntity> NEWEST_FIRST = Comparator
            .comparing(MatchingEntity::createdAt, Comparator.nullsLast(Comparator.<LocalDateTime>reverseOrder()))
            .thenComparing(MatchingEntity::entityType)
            .thenComparing(MatchingEntity::entityId);
    private final BuddyMatchingMapper mapper;
    private final BuddyMapper buddyMapper;
    private final SchoolMapper schools;
    private final BuddyMatchingPolicy policy;
    private final Clock clock;

    @Autowired
    public BuddyMatchingService(BuddyMatchingMapper mapper, BuddyMapper buddyMapper, SchoolMapper schools,
            BuddyMatchingPolicy policy) {
        this(mapper, buddyMapper, schools, policy, Clock.system(TimeZones.SHANGHAI));
    }

    BuddyMatchingService(BuddyMatchingMapper mapper, BuddyMapper buddyMapper, SchoolMapper schools,
            BuddyMatchingPolicy policy, Clock clock) {
        this.mapper = mapper;
        this.buddyMapper = buddyMapper;
        this.schools = schools;
        this.policy = policy;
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
        Profile profile = buddyMapper.profile(schoolId, UserContext.requireUserId());
        if (profile == null || !"approved".equals(profile.getAuthStatus()) || !"student".equals(profile.getIdentity())) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅本校已认证在校生可使用智能成局");
        }
        return profile;
    }

    public List<ActivityOptionVO> catalog() {
        school();
        return BuddyActivityCatalog.CATEGORIES.stream()
                .map(item -> new ActivityOptionVO(item.value(), item.label(), item.projects(), item.keywords()))
                .toList();
    }

    public List<IntentVO> intents() {
        Long schoolId = school();
        return mapper.intents(schoolId, UserContext.requireUserId()).stream().map(this::toVO).toList();
    }

    @Transactional
    public IntentVO createIntent(IntentReq request) {
        Long schoolId = school();
        Profile owner = student(schoolId);
        validate(request);
        Intent intent = new Intent();
        intent.setSchoolId(schoolId);
        intent.setOwnerId(owner.getId());
        apply(intent, request);
        intent.setStatus("active");
        intent.setVersion(1);
        mapper.insert(intent);
        refreshSchool(schoolId);
        return toVO(intent);
    }

    @Transactional
    public IntentVO updateIntent(Long id, IntentReq request) {
        Long schoolId = school();
        Profile owner = student(schoolId);
        validate(request);
        Intent existing = mapper.lockIntent(schoolId, id);
        if (existing == null || !owner.getId().equals(existing.getOwnerId()) || !"active".equals(existing.getStatus())) {
            throw new BizException(ErrorCode.NOT_FOUND, "可编辑的意向不存在");
        }
        apply(existing, request);
        existing.setUpdatedAt(now());
        if (mapper.updateIntent(existing) == 0) throw new BizException(ErrorCode.BAD_REQUEST, "意向状态已变化，请刷新后重试");
        mapper.removeEntityFromGroups(schoolId, "INTENT", id);
        mapper.invalidateGroups(schoolId, now());
        releaseInvalidated(schoolId, now());
        existing.setVersion(existing.getVersion() + 1);
        refreshSchool(schoolId);
        return toVO(existing);
    }

    /** 有效意向直接撤销；已选组的意向在成局前也可撤销，撤销后退出该候选组并释放这次选择。 */
    @Transactional
    public void cancelIntent(Long id) {
        Long schoolId = school();
        Long ownerId = student(schoolId).getId();
        Intent intent = mapper.lockIntent(schoolId, id);
        if (intent == null || !ownerId.equals(intent.getOwnerId())
                || !("active".equals(intent.getStatus()) || "committed".equals(intent.getStatus()))) {
            throw new BizException(ErrorCode.NOT_FOUND, "有效意向不存在");
        }
        Long committedGroupId = "committed".equals(intent.getStatus()) ? intent.getCommittedGroupId() : null;
        if (committedGroupId != null) {
            CandidateGroup group = mapper.lockGroup(schoolId, committedGroupId);
            if (group != null && "selected".equals(group.getStatus())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "这个组已经成局，不能撤销意向，可点成员头像私聊沟通");
            }
        }
        LocalDateTime current = now();
        if (mapper.cancelIntent(schoolId, id, ownerId, current) == 0) {
            throw new BizException(ErrorCode.NOT_FOUND, "有效意向不存在");
        }
        mapper.removeEntityFromGroups(schoolId, "INTENT", id);
        if (committedGroupId != null) mapper.releaseCommitmentIfLeft(schoolId, ownerId, committedGroupId);
        mapper.invalidateGroups(schoolId, current);
        releaseInvalidated(schoolId, current);
    }

    private void validate(IntentReq request) {
        BuddyActivityCatalog.requireProject(request.activityCategory(), request.activityProject());
        BuddyActivityCatalog.requireKeywords(request.keywords());
        if (request.minimumPeople() > request.maximumPeople()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "最少人数不能大于最多人数");
        }
        LocalDateTime current = now();
        LocalDateTime earliest = null;
        for (var window : request.timeWindows()) {
            if (!window.end().isAfter(window.start()) || !window.end().isAfter(current)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "每个可选时间段都必须有效且尚未结束");
            }
            if (earliest == null || window.start().isBefore(earliest)) earliest = window.start();
        }
        if (!request.matchingDeadline().isAfter(current) || earliest == null || request.matchingDeadline().isAfter(earliest)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "最晚确定时间须晚于现在且不晚于最早活动时间");
        }
    }

    private void apply(Intent intent, IntentReq request) {
        intent.setActivityCategory(request.activityCategory());
        intent.setActivityProject(request.activityProject());
        intent.setTimeWindows(BuddyMatchingJson.writeWindows(request.timeWindows()));
        intent.setMinimumPeople(request.minimumPeople());
        intent.setMaximumPeople(request.maximumPeople());
        intent.setMatchingDeadline(request.matchingDeadline());
        intent.setOrganizerWillingness(request.organizerWillingness());
        intent.setKeywords(BuddyMatchingJson.writeStrings(request.keywords().stream().map(String::trim).toList()));
    }

    @Transactional
    public List<CandidateGroupVO> candidates() {
        Long schoolId = school();
        student(schoolId);
        refreshSchool(schoolId);
        Long userId = UserContext.requireUserId();
        List<CandidateGroupVO> result = new ArrayList<>();
        for (CandidateGroup group : mapper.groupsForUser(schoolId, userId, now())) {
            if (mapper.groupBlockedPair(schoolId, group.getId()) > 0) {
                mapper.invalidateGroup(schoolId, group.getId(), now());
                releaseInvalidated(schoolId, now());
                continue;
            }
            String decision = mapper.decision(schoolId, group.getId(), userId);
            if ("rejected".equals(decision)) continue;
            mapper.markShown(IdWorker.getId(), schoolId, group.getId(), userId, now());
            result.add(toVO(group, decision == null ? "shown" : decision));
        }
        return result;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CandidateGroupVO decide(Long id, CandidateDecisionReq request) {
        Long schoolId = school();
        Long userId = student(schoolId).getId();
        CandidateGroup group = mapper.lockGroup(schoolId, id);
        if (group == null || !"active".equals(group.getStatus()) || !group.getExpiresAt().isAfter(now())) {
            throw new BizException(ErrorCode.NOT_FOUND, "候选组已失效");
        }
        if (!Objects.equals(group.getVersion(), request.expectedVersion())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "候选组已更新，请刷新后再选择");
        }
        if (mapper.userInGroup(schoolId, id, userId) == 0) {
            throw new BizException(ErrorCode.FORBIDDEN, "你不在这个候选组中");
        }
        if (mapper.groupBlockedPair(schoolId, id) > 0) {
            mapper.invalidateGroup(schoolId, id, now());
            releaseInvalidated(schoolId, now());
            throw new BizException(ErrorCode.BAD_REQUEST, "候选成员关系已变化，请刷新候选组");
        }
        LocalDateTime current = now();
        if ("reject".equals(request.decision())) {
            mapper.choose(IdWorker.getId(), schoolId, id, userId, "rejected", current, current);
            mapper.invalidateGroup(schoolId, id, current);
            releaseInvalidated(schoolId, current);
            mapper.audit(IdWorker.getId(), schoolId, "REJECT_GROUP", id, group.getPolicyName(), null, current);
            group = mapper.group(schoolId, id);
            return toVO(group, "rejected");
        }
        if ("accepted".equals(mapper.decision(schoolId, id, userId))) return toVO(group, "accepted");
        // 选择只锁定本组里的这条意向 / 帖子：同一个人其他项目的意向照常匹配、可以各自选组。
        int claimed = mapper.commitGroupIntents(schoolId, userId, id, current)
                + mapper.stopGroupPostRecruitment(schoolId, userId, id, current);
        if (claimed < mapper.userInGroup(schoolId, id, userId)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "这条意向已经选择了另一个候选组，请刷新");
        }
        mapper.commit(IdWorker.getId(), schoolId, userId, id, current);
        mapper.choose(IdWorker.getId(), schoolId, id, userId, "accepted", current, current);
        mapper.removeGroupEntitiesFromOtherGroups(schoolId, userId, id);
        mapper.invalidateGroups(schoolId, current);
        releaseInvalidated(schoolId, current);
        int ownerCount = mapper.ownerCount(schoolId, id);
        if (ownerCount >= group.getMinimumPeople() && ownerCount == mapper.acceptedCount(schoolId, id)) {
            mapper.selectGroup(schoolId, id, current);
        }
        mapper.audit(IdWorker.getId(), schoolId, "SELECT_GROUP", id, group.getPolicyName(), null, current);
        group = mapper.group(schoolId, id);
        return toVO(group, "accepted");
    }

    @Transactional
    public int refreshSchool(Long schoolId) {
        LocalDateTime current = now();
        mapper.expireIntents(schoolId, current);
        mapper.invalidateGroups(schoolId, current);
        releaseInvalidated(schoolId, current);
        List<MatchingEntity> entities = new ArrayList<>();
        for (Intent intent : mapper.activeIntents(schoolId, current, MAX_ACTIVE_MATCHING_ENTITIES)) {
            List<TimeWindow> windows = BuddyMatchingJson.readWindows(intent.getTimeWindows()).stream()
                    .map(window -> new TimeWindow(window.start(), window.end())).toList();
            if (!windows.isEmpty()) entities.add(new MatchingEntity("INTENT", intent.getId(), intent.getOwnerId(),
                    intent.getActivityCategory(), intent.getActivityProject(), windows,
                    intent.getMinimumPeople(), intent.getMaximumPeople(), intent.getMatchingDeadline(),
                    Boolean.TRUE.equals(intent.getOrganizerWillingness()), BuddyMatchingJson.readStrings(intent.getKeywords()),
                    intent.getCreatedAt()));
        }
        for (Post post : mapper.activePosts(schoolId, current, MAX_ACTIVE_MATCHING_ENTITIES)) {
            if (post.getActivityProject() == null || post.getActivityTime() == null) continue;
            LocalDateTime end = post.getActivityEndTime() == null ? post.getActivityTime().plusHours(2) : post.getActivityEndTime();
            entities.add(new MatchingEntity("POST", post.getId(), post.getAuthorId(), post.getCategory(),
                    post.getActivityProject(), List.of(new TimeWindow(post.getActivityTime(), end)),
                    post.getMinimumPeople() == null ? 2 : post.getMinimumPeople(), post.getCapacity(),
                    post.getMatchingDeadline() == null ? post.getActivityTime() : post.getMatchingDeadline(), true,
                    BuddyMatchingJson.readStrings(post.getMatchKeywords()), post.getCreatedAt()));
        }
        entities.sort(Comparator.comparing(MatchingEntity::createdAt)
                .thenComparing(MatchingEntity::entityType)
                .thenComparing(MatchingEntity::entityId));
        if (entities.size() > MAX_ACTIVE_MATCHING_ENTITIES) {
            entities = new ArrayList<>(entities.subList(0, MAX_ACTIVE_MATCHING_ENTITIES));
        }
        int created = 0;
        for (CandidateProposal proposal : policy.propose(schoolId, entities, 40)) {
            // 用最新加入的两条判重：老组合再加进一条新发布的意向是新推荐，不能因为老成员以前组过就整组丢弃。
            List<MatchingEntity> newestFirst = proposal.members().stream().sorted(NEWEST_FIRST).toList();
            MatchingEntity first = newestFirst.get(0);
            MatchingEntity second = newestFirst.get(1);
            if (mapper.activePair(schoolId, first.entityType(), first.entityId(),
                    second.entityType(), second.entityId()) > 0) continue;
            if (containsBlockedPair(schoolId, proposal.members())) continue;
            if (createGroup(schoolId, proposal, current)) created++;
        }
        return created;
    }

    private boolean createGroup(Long schoolId, CandidateProposal proposal, LocalDateTime current) {
        CandidateGroup group = new CandidateGroup();
        group.setId(IdWorker.getId());
        group.setSchoolId(schoolId);
        group.setActivityCategory(proposal.members().get(0).activityCategory());
        group.setActivityProject(proposal.members().get(0).activityProject());
        group.setSuggestedStart(proposal.suggestedStart());
        group.setSuggestedEnd(proposal.suggestedEnd());
        group.setMinimumPeople(proposal.members().stream().mapToInt(MatchingEntity::minimumPeople).max().orElse(2));
        group.setMaximumPeople(proposal.members().stream().mapToInt(MatchingEntity::maximumPeople).min().orElse(2));
        group.setScore(decimal(proposal.score()));
        group.setTimeScore(decimal(proposal.timeScore()));
        group.setStatus("active");
        group.setVersion(1);
        group.setPolicyName(proposal.policyName());
        group.setActiveSignature(signature(proposal.members()));
        group.setExpiresAt(proposal.expiresAt());
        group.setCreatedAt(current);
        group.setUpdatedAt(current);
        if (mapper.insertGroup(group) == 0) return false;
        for (MatchingEntity member : proposal.members()) {
            mapper.insertGroupEntity(IdWorker.getId(), schoolId, group.getId(), member.entityType(),
                    member.entityId(), member.ownerId(), current);
        }
        String payload = "{\"entityIds\":[\"" + proposal.members().stream()
                .map(member -> member.entityId().toString()).collect(java.util.stream.Collectors.joining("\",\"")) + "\"]}";
        mapper.audit(IdWorker.getId(), schoolId, "CREATE_GROUP", group.getId(), proposal.policyName(), payload, current);
        return true;
    }

    private BigDecimal decimal(double value) {
        return BigDecimal.valueOf(value).setScale(6, RoundingMode.HALF_UP);
    }

    private boolean containsBlockedPair(Long schoolId, List<MatchingEntity> members) {
        for (int left = 0; left < members.size(); left++) {
            for (int right = left + 1; right < members.size(); right++) {
                if (mapper.blocked(schoolId, members.get(left).ownerId(), members.get(right).ownerId()) > 0) return true;
            }
        }
        return false;
    }

    private String signature(List<MatchingEntity> members) {
        String raw = members.stream().map(member -> member.entityType() + ":" + member.entityId()).sorted()
                .collect(java.util.stream.Collectors.joining("|"));
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is unavailable", error);
        }
    }

    public void expire(Long schoolId, LocalDateTime current) {
        mapper.expireIntents(schoolId, current);
        mapper.invalidateGroups(schoolId, current);
        releaseInvalidated(schoolId, current);
    }

    private void releaseInvalidated(Long schoolId, LocalDateTime current) {
        mapper.reactivateInvalidatedIntents(schoolId, current);
        mapper.reactivateInvalidatedPosts(schoolId, current);
        mapper.releaseInvalidatedCommitments(schoolId);
    }

    public PageVO<CandidateAdminVO> adminGroups(Long schoolId, int page, int size) {
        adminSchool(schoolId);
        if (page < 1 || page > 10000 || size < 1 || size > 50) {
            throw new BizException(ErrorCode.BAD_REQUEST, "page 需为 1..10000，pageSize 需为 1..50");
        }
        List<CandidateAdminVO> items = mapper.adminGroups(schoolId, (page - 1) * size, size).stream()
                .map(this::toAdminVO).toList();
        return new PageVO<>(items, mapper.adminGroupCount(schoolId), page, size);
    }

    public MatchingPolicyStatusVO adminPolicyStatus(Long schoolId) {
        adminSchool(schoolId);
        var status = policy.status();
        return new MatchingPolicyStatusVO(status.configuredPolicy(), status.activePolicy(), status.modelReady(),
                status.usingFallback(), status.detail());
    }

    private void adminSchool(Long schoolId) {
        if (!"admin".equals(UserContext.getRole())) throw new BizException(ErrorCode.FORBIDDEN);
        if (schoolId == null || schools.selectById(schoolId) == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请选择有效学校");
        }
    }

    private IntentVO toVO(Intent intent) {
        List<TimeWindowVO> windows = BuddyMatchingJson.readWindows(intent.getTimeWindows()).stream()
                .map(window -> new TimeWindowVO(window.start(), window.end())).toList();
        return new IntentVO(intent.getId().toString(), intent.getActivityCategory(), intent.getActivityProject(),
                windows, intent.getMinimumPeople(), intent.getMaximumPeople(), intent.getMatchingDeadline(),
                Boolean.TRUE.equals(intent.getOrganizerWillingness()), BuddyMatchingJson.readStrings(intent.getKeywords()),
                intent.getStatus(), intent.getCommittedGroupId() == null ? null : intent.getCommittedGroupId().toString(),
                intent.getVersion(), intent.getCreatedAt());
    }

    private CandidateGroupVO toVO(CandidateGroup group, String decision) {
        List<CandidateMemberVO> members = mapper.members(group.getSchoolId(), group.getId()).stream()
                .map(this::toMemberVO).toList();
        return new CandidateGroupVO(group.getId().toString(), group.getActivityCategory(), group.getActivityProject(),
                group.getSuggestedStart(), group.getSuggestedEnd(), group.getMinimumPeople(), group.getMaximumPeople(),
                group.getScore().doubleValue(), group.getTimeScore().doubleValue(), group.getStatus(), group.getVersion(),
                group.getPolicyName(), group.getExpiresAt(), decision, members);
    }

    private CandidateMemberVO toMemberVO(CandidateMember member) {
        return new CandidateMemberVO(member.getUserId().toString(), member.getNickname(),
                member.getEntityType().toLowerCase(), member.getEntityId().toString(), member.getTitle(),
                member.getActivityProject(), BuddyMatchingJson.readStrings(member.getKeywords()),
                "accepted".equals(member.getDecision()));
    }

    private CandidateAdminVO toAdminVO(CandidateAdminRow group) {
        return new CandidateAdminVO(group.getId().toString(), group.getActivityProject(), group.getStatus(),
                group.getScore().doubleValue(), group.getPolicyName(), group.getVersion(), group.getMemberCount(),
                group.getAcceptedCount(), group.getExpiresAt(), group.getCreatedAt());
    }
}
