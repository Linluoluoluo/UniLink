package com.unilink.server.service;

import com.unilink.server.common.BizException;
import com.unilink.server.common.ErrorCode;
import com.unilink.server.common.UserContext;
import com.unilink.server.dto.admin.AdminUserDtos.AdminUserDetailVO;
import com.unilink.server.dto.admin.AdminUserDtos.AdminUserPostVO;
import com.unilink.server.dto.admin.AdminUserDtos.AdminUserStatsVO;
import com.unilink.server.dto.admin.AdminUserDtos.AdminUserVO;
import com.unilink.server.dto.admin.AdminUserDtos.ModerationReq;
import com.unilink.server.dto.chat.ChatDtos.AdminConversationVO;
import com.unilink.server.dto.chat.ChatDtos.PageVO;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.UserModerationMapper;
import com.unilink.server.mapper.UserModerationMapper.AdminUserRow;
import com.unilink.server.mapper.UserModerationMapper.UserStatsRow;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 管理后台「成员管理」。schoolId 为 0 表示尚未绑定学校的成员（未完成身份认证），
 * 其余查询都限定在所选学校内，保持同校数据隔离。
 */
@Service
public class AdminUserService {

    private static final Set<String> STATUSES = Set.of("", "normal", "muted", "banned");

    private final UserModerationMapper mapper;
    private final SchoolMapper schools;

    public AdminUserService(UserModerationMapper mapper, SchoolMapper schools) {
        this.mapper = mapper;
        this.schools = schools;
    }

    public PageVO<AdminUserVO> list(Long schoolId, String keyword, String status, int page, int size) {
        long scope = scope(schoolId);
        if (page < 1 || page > 10000 || size < 1 || size > 50) {
            throw new BizException(ErrorCode.BAD_REQUEST, "page 需为 1..10000，pageSize 需为 1..50");
        }
        String cleanStatus = status == null ? "" : status.trim();
        if (!STATUSES.contains(cleanStatus)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "状态筛选不合法");
        }
        String cleanKeyword = keyword == null ? "" : keyword.trim();
        if (cleanKeyword.length() > 50) {
            throw new BizException(ErrorCode.BAD_REQUEST, "搜索关键词不超过 50 字");
        }
        LocalDateTime now = UserModerationService.now();
        List<AdminUserVO> items = mapper.users(scope, cleanKeyword, cleanStatus, now, (page - 1) * size, size)
                .stream().map(row -> toVO(row, now)).toList();
        return new PageVO<>(items, mapper.userCount(scope, cleanKeyword, cleanStatus, now), page, size);
    }

    public AdminUserStatsVO stats(Long schoolId) {
        long scope = scope(schoolId);
        LocalDateTime now = UserModerationService.now();
        UserStatsRow row = mapper.stats(scope, now, now.minusDays(7));
        return new AdminUserStatsVO(value(row.getTotal()), value(row.getApproved()), value(row.getPending()),
                value(row.getBanned()), value(row.getMuted()), value(row.getNewThisWeek()));
    }

    public AdminUserDetailVO detail(Long schoolId, Long userId) {
        long scope = scope(schoolId);
        LocalDateTime now = UserModerationService.now();
        AdminUserVO user = toVO(requireUser(scope, userId), now);
        if (scope == 0) {
            return new AdminUserDetailVO(user, List.of(), List.of());
        }
        List<AdminConversationVO> conversations = mapper.conversations(scope, userId).stream()
                .map(row -> new AdminConversationVO(String.valueOf(row.getId()), row.getLowNickname(),
                        row.getHighNickname(), row.getLastContent(), row.getLastAt(),
                        row.getMessageCount() == null ? 0 : row.getMessageCount()))
                .toList();
        List<AdminUserPostVO> posts = mapper.posts(scope, userId).stream()
                .map(row -> new AdminUserPostVO(String.valueOf(row.getId()), row.getType(), row.getTitle(),
                        row.getContent(), row.getActivityTime(), Boolean.TRUE.equals(row.getHidden()),
                        row.getModerationReason(), row.getCreatedAt()))
                .toList();
        return new AdminUserDetailVO(user, conversations, posts);
    }

    public AdminUserVO mute(Long userId, ModerationReq req) {
        return moderate(userId, req, false);
    }

    public AdminUserVO ban(Long userId, ModerationReq req) {
        return moderate(userId, req, true);
    }

    @Transactional
    public void delete(Long schoolId, Long userId) {
        long scope = scope(schoolId);
        AdminUserRow target = requireUser(scope, userId);
        if ("admin".equals(target.getRole()) || userId.equals(UserContext.getUserId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "不能删除管理员账号");
        }
        LocalDateTime now = UserModerationService.now();
        long uid = target.getId();

        mapper.deleteVerificationCodesByUser(uid);
        mapper.deleteVerificationRecords(uid);

        mapper.invalidateCandidateGroupsOfUser(uid, now);
        mapper.deleteBuddyMatchCommitments(uid);
        mapper.deleteBuddyCandidateChoices(uid);
        mapper.deleteBuddyCandidateEntitiesByOwner(uid);
        mapper.deleteBuddyIntents(uid);

        List<Long> joinedPosts = safeList(mapper.joinedOtherPostIds(uid));
        List<Long> huggedPosts = safeList(mapper.huggedOtherPostIds(uid));
        List<Long> commentedPosts = safeList(mapper.commentedOtherPostIds(uid));
        mapper.deleteUserActivityResponses(uid);
        mapper.deleteUserActivityChanges(uid);
        mapper.deleteUserPostMemberships(uid);
        mapper.deleteUserTreeholeHugs(uid);
        mapper.deleteUserPostLikes(uid);
        mapper.deleteUserPostComments(uid);
        mapper.deleteUserPostReports(uid);
        for (Long postId : joinedPosts) {
            mapper.recountPostJoined(postId, now);
        }
        for (Long postId : huggedPosts) {
            mapper.recountPostHugs(postId);
        }
        for (Long postId : commentedPosts) {
            mapper.recountPostComments(postId);
        }

        for (Long postId : safeList(mapper.authoredPostIds(uid))) {
            mapper.deletePostActivityResponses(postId);
            mapper.deletePostActivityChanges(postId);
            mapper.deletePostMembers(postId);
            mapper.deletePostTreeholeHugs(postId);
            mapper.deletePostLikes(postId);
            mapper.deletePostComments(postId);
            mapper.deletePostReports(postId);
            mapper.deletePostCandidateEntities(postId);
        }
        mapper.deleteAuthoredPosts(uid);

        mapper.deleteTeamProfile(uid);
        List<Long> affectedGaps = safeList(mapper.affectedOtherTeamGapIds(uid));
        mapper.deleteUserTeamMemberships(uid);
        mapper.deleteUserTeamApplications(uid);
        for (Long gapId : affectedGaps) {
            mapper.recountTeamGap(gapId, now);
        }

        for (Long teamId : safeList(mapper.ownedTeamIds(uid))) {
            mapper.deleteTeamMembersByTeam(teamId);
            mapper.deleteTeamApplicationsByTeam(teamId);
            mapper.deleteTeamGapsByTeam(teamId);
        }
        mapper.deleteOwnedTeams(uid);

        for (Long conversationId : safeList(mapper.userConversationIds(uid))) {
            mapper.deleteMessagesByConversation(conversationId);
            mapper.deleteIcebreakersByConversation(conversationId);
        }
        mapper.deleteMessagesBySender(uid);
        mapper.deleteUserConversations(uid);
        mapper.deleteUserBlocks(uid);
        mapper.deleteUserFriendRequests(uid);
        mapper.deleteUserFriendships(uid);
        mapper.deleteUserChatGroupMembers(uid);
        mapper.deleteUserChatGroups(uid);
        mapper.deleteUserInfoFavorites(uid);
        mapper.deleteUserWorkflowNotices(uid);
        mapper.deleteUserWorkflowAudits(uid);

        if (mapper.deleteUser(scope, uid) != 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "成员不存在");
        }
    }

    private static List<Long> safeList(List<Long> items) {
        return items == null ? List.of() : items;
    }

    private AdminUserVO moderate(Long userId, ModerationReq req, boolean ban) {
        long scope = scope(req.schoolId());
        AdminUserRow target = requireUser(scope, userId);
        if ("admin".equals(target.getRole()) || userId.equals(UserContext.getUserId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "不能禁言或封禁管理员账号");
        }
        LocalDateTime now = UserModerationService.now();
        int days = req.days();
        LocalDateTime until = days == 0 ? null : days < 0 ? UserModerationService.PERMANENT : now.plusDays(days);
        String reason = req.reason() == null ? "" : req.reason().trim();
        if (until != null && reason.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请填写处罚原因，用户会看到这条原因");
        }
        String note = until == null ? target.getModerationNote() : reason;
        int updated = ban ? mapper.ban(scope, userId, until, note, now) : mapper.mute(scope, userId, until, note, now);
        if (updated != 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "成员不存在");
        }
        return toVO(requireUser(scope, userId), now);
    }

    private AdminUserRow requireUser(long scope, Long userId) {
        AdminUserRow row = userId == null ? null : mapper.user(scope, userId);
        if (row == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "成员不存在");
        }
        return row;
    }

    private long scope(Long schoolId) {
        if (schoolId == null || schoolId < 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请选择学校");
        }
        if (schoolId > 0 && schools.selectById(schoolId) == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "学校不存在");
        }
        return schoolId;
    }

    private static AdminUserVO toVO(AdminUserRow row, LocalDateTime now) {
        boolean banned = UserModerationService.active(row.getBannedUntil(), now);
        boolean muted = UserModerationService.active(row.getMutedUntil(), now);
        return new AdminUserVO(String.valueOf(row.getId()), row.getSchoolId(), row.getEmail(), row.getNickname(),
                row.getRealName(), row.getIdentity(), row.getAuthStatus(), row.getRole(), row.getCollege(),
                row.getMajor(), row.getGrade(), row.getAvatar(), row.getCreatedAt(), value(row.getMessageCount()),
                value(row.getPostCount()), banned, banned ? row.getBannedUntil() : null, muted,
                muted ? row.getMutedUntil() : null, row.getModerationNote(),
                Boolean.TRUE.equals(row.getTreeholeBanned()));
    }

    private static long value(Long value) {
        return value == null ? 0 : value;
    }
}
