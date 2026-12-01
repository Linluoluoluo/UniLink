package com.unilink.server.mapper;

import com.unilink.server.entity.chat.ChatModels.AdminConversationRow;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 管理后台「成员管理」：成员列表、统计、成员的会话与发布内容，以及禁言 / 封号。 */
@Mapper
public interface UserModerationMapper {

    /** schoolId 为 0 表示尚未绑定学校（未完成身份认证）的成员。 */
    String SCOPE = "<choose><when test='schoolId == 0'>u.school_id IS NULL</when>"
            + "<otherwise>u.school_id=#{schoolId}</otherwise></choose>";

    String FILTER = " FROM unilink_user u WHERE " + SCOPE
            + "<if test='keyword != null and keyword != \"\"'> AND (u.nickname LIKE CONCAT('%',#{keyword},'%')"
            + " OR u.email LIKE CONCAT('%',#{keyword},'%') OR u.real_name LIKE CONCAT('%',#{keyword},'%'))</if>"
            + "<if test='status == \"banned\"'> AND u.banned_until &gt; #{now}</if>"
            + "<if test='status == \"muted\"'> AND u.muted_until &gt; #{now}</if>"
            + "<if test='status == \"normal\"'> AND (u.banned_until IS NULL OR u.banned_until &lt;= #{now})"
            + " AND (u.muted_until IS NULL OR u.muted_until &lt;= #{now})</if>";

    @Select("SELECT banned_until, muted_until, moderation_note FROM unilink_user WHERE id=#{id}")
    ModerationStatus status(@Param("id") long id);

    @Select("<script>SELECT u.id, u.school_id, u.email, u.nickname, u.real_name, u.identity, u.auth_status, u.role,"
            + " u.college, u.major, u.grade, u.avatar, u.created_at, u.banned_until, u.muted_until, u.moderation_note,"
            + " u.treehole_banned,"
            + " (SELECT COUNT(*) FROM chat_message m WHERE m.sender_id=u.id) AS message_count,"
            + " (SELECT COUNT(*) FROM post p WHERE p.author_id=u.id) AS post_count"
            + FILTER + " ORDER BY u.created_at DESC, u.id DESC LIMIT #{limit} OFFSET #{offset}</script>")
    List<AdminUserRow> users(@Param("schoolId") long schoolId, @Param("keyword") String keyword,
            @Param("status") String status, @Param("now") LocalDateTime now,
            @Param("offset") int offset, @Param("limit") int limit);

    @Select("<script>SELECT COUNT(*)" + FILTER + "</script>")
    long userCount(@Param("schoolId") long schoolId, @Param("keyword") String keyword,
            @Param("status") String status, @Param("now") LocalDateTime now);

    @Select("<script>SELECT u.id, u.school_id, u.email, u.nickname, u.real_name, u.identity, u.auth_status, u.role,"
            + " u.college, u.major, u.grade, u.avatar, u.created_at, u.banned_until, u.muted_until, u.moderation_note,"
            + " u.treehole_banned,"
            + " (SELECT COUNT(*) FROM chat_message m WHERE m.sender_id=u.id) AS message_count,"
            + " (SELECT COUNT(*) FROM post p WHERE p.author_id=u.id) AS post_count"
            + " FROM unilink_user u WHERE " + SCOPE + " AND u.id=#{id}</script>")
    AdminUserRow user(@Param("schoolId") long schoolId, @Param("id") long id);

    @Select("<script>SELECT COUNT(*) AS total,"
            + " COALESCE(SUM(u.auth_status='approved'),0) AS approved,"
            + " COALESCE(SUM(u.auth_status='pending'),0) AS pending,"
            + " COALESCE(SUM(u.banned_until &gt; #{now}),0) AS banned,"
            + " COALESCE(SUM(u.muted_until &gt; #{now}),0) AS muted,"
            + " COALESCE(SUM(u.created_at &gt;= #{weekAgo}),0) AS new_this_week"
            + " FROM unilink_user u WHERE " + SCOPE + "</script>")
    UserStatsRow stats(@Param("schoolId") long schoolId, @Param("now") LocalDateTime now,
            @Param("weekAgo") LocalDateTime weekAgo);

    @Select("""
            SELECT c.id, lu.nickname AS low_nickname, hu.nickname AS high_nickname,
                   (SELECT m.content FROM chat_message m
                     WHERE m.school_id=c.school_id AND m.conversation_id=c.id
                     ORDER BY m.id DESC LIMIT 1) AS last_content,
                   (SELECT m.created_at FROM chat_message m
                     WHERE m.school_id=c.school_id AND m.conversation_id=c.id
                     ORDER BY m.id DESC LIMIT 1) AS last_at,
                   (SELECT COUNT(*) FROM chat_message m
                     WHERE m.school_id=c.school_id AND m.conversation_id=c.id) AS message_count
            FROM conversation c
            JOIN unilink_user lu ON lu.school_id=c.school_id AND lu.id=c.user_low
            JOIN unilink_user hu ON hu.school_id=c.school_id AND hu.id=c.user_high
            WHERE c.school_id=#{schoolId} AND (c.user_low=#{userId} OR c.user_high=#{userId})
            ORDER BY c.updated_at DESC, c.id DESC
            LIMIT 50
            """)
    List<AdminConversationRow> conversations(@Param("schoolId") long schoolId, @Param("userId") long userId);

    @Select("""
            SELECT id, type, title, content, activity_time, hidden, moderation_reason, created_at
            FROM post
            WHERE school_id=#{schoolId} AND author_id=#{userId}
            ORDER BY created_at DESC, id DESC
            LIMIT 30
            """)
    List<UserPostRow> posts(@Param("schoolId") long schoolId, @Param("userId") long userId);

    @Update("<script>UPDATE unilink_user u SET u.muted_until=#{until}, u.moderation_note=#{note}, u.updated_at=#{now}"
            + " WHERE " + SCOPE + " AND u.id=#{id}</script>")
    int mute(@Param("schoolId") long schoolId, @Param("id") long id, @Param("until") LocalDateTime until,
            @Param("note") String note, @Param("now") LocalDateTime now);

    @Update("<script>UPDATE unilink_user u SET u.banned_until=#{until}, u.moderation_note=#{note}, u.updated_at=#{now}"
            + " WHERE " + SCOPE + " AND u.id=#{id}</script>")
    int ban(@Param("schoolId") long schoolId, @Param("id") long id, @Param("until") LocalDateTime until,
            @Param("note") String note, @Param("now") LocalDateTime now);

    @Delete("""
            DELETE vc FROM verification_code vc
            JOIN unilink_user u
              ON (vc.email = u.email OR (u.verified_email IS NOT NULL AND vc.email = u.verified_email))
            WHERE u.id = #{userId}
            """)
    int deleteVerificationCodesByUser(@Param("userId") long userId);

    @Delete("DELETE FROM verification_record WHERE user_id = #{userId}")
    int deleteVerificationRecords(@Param("userId") long userId);

    @Update("""
            UPDATE buddy_candidate_group g
            JOIN buddy_candidate_choice c ON c.group_id = g.id
            SET g.status = 'invalidated', g.active_signature = NULL, g.updated_at = #{now}
            WHERE c.user_id = #{userId} AND g.status = 'active'
            """)
    int invalidateCandidateGroupsOfUser(@Param("userId") long userId, @Param("now") LocalDateTime now);

    @Delete("DELETE FROM buddy_match_commitment WHERE user_id = #{userId}")
    int deleteBuddyMatchCommitments(@Param("userId") long userId);

    @Delete("DELETE FROM buddy_candidate_choice WHERE user_id = #{userId}")
    int deleteBuddyCandidateChoices(@Param("userId") long userId);

    @Delete("DELETE FROM buddy_candidate_entity WHERE owner_id = #{userId}")
    int deleteBuddyCandidateEntitiesByOwner(@Param("userId") long userId);

    @Delete("DELETE FROM buddy_intent WHERE owner_id = #{userId}")
    int deleteBuddyIntents(@Param("userId") long userId);

    @Select("SELECT DISTINCT pm.post_id FROM post_member pm JOIN post p ON p.id = pm.post_id WHERE pm.user_id = #{userId} AND p.author_id <> #{userId}")
    List<Long> joinedOtherPostIds(@Param("userId") long userId);

    @Select("SELECT DISTINCT th.post_id FROM treehole_hug th JOIN post p ON p.id = th.post_id WHERE th.user_id = #{userId} AND p.author_id <> #{userId}")
    List<Long> huggedOtherPostIds(@Param("userId") long userId);

    @Select("SELECT DISTINCT pc.post_id FROM post_comment pc JOIN post p ON p.id = pc.post_id WHERE pc.author_id = #{userId} AND p.author_id <> #{userId}")
    List<Long> commentedOtherPostIds(@Param("userId") long userId);

    @Delete("DELETE FROM activity_response WHERE user_id = #{userId}")
    int deleteUserActivityResponses(@Param("userId") long userId);

    @Delete("DELETE FROM activity_change WHERE created_by = #{userId} OR target_user_id = #{userId}")
    int deleteUserActivityChanges(@Param("userId") long userId);

    @Delete("DELETE FROM post_member WHERE user_id = #{userId}")
    int deleteUserPostMemberships(@Param("userId") long userId);

    @Delete("DELETE FROM treehole_hug WHERE user_id = #{userId}")
    int deleteUserTreeholeHugs(@Param("userId") long userId);

    @Delete("DELETE FROM post_like WHERE user_id = #{userId}")
    int deleteUserPostLikes(@Param("userId") long userId);

    @Delete("DELETE FROM post_comment WHERE author_id = #{userId}")
    int deleteUserPostComments(@Param("userId") long userId);

    @Delete("DELETE FROM post_report WHERE reporter_id = #{userId}")
    int deleteUserPostReports(@Param("userId") long userId);

    @Update("""
            UPDATE post
            SET joined_count = (SELECT COUNT(*) FROM post_member WHERE post_id = #{postId} AND state = 'joined'),
                updated_at = #{now}
            WHERE id = #{postId}
            """)
    int recountPostJoined(@Param("postId") long postId, @Param("now") LocalDateTime now);

    @Update("UPDATE post SET hug_count = (SELECT COUNT(*) FROM treehole_hug WHERE post_id = #{postId}) WHERE id = #{postId}")
    int recountPostHugs(@Param("postId") long postId);

    @Update("UPDATE post SET comment_count = (SELECT COUNT(*) FROM post_comment WHERE post_id = #{postId} AND hidden = FALSE) WHERE id = #{postId}")
    int recountPostComments(@Param("postId") long postId);

    @Select("SELECT id FROM post WHERE author_id = #{userId}")
    List<Long> authoredPostIds(@Param("userId") long userId);

    @Delete("DELETE FROM activity_response WHERE post_id = #{postId}")
    int deletePostActivityResponses(@Param("postId") long postId);

    @Delete("DELETE FROM activity_change WHERE post_id = #{postId}")
    int deletePostActivityChanges(@Param("postId") long postId);

    @Delete("DELETE FROM post_member WHERE post_id = #{postId}")
    int deletePostMembers(@Param("postId") long postId);

    @Delete("DELETE FROM treehole_hug WHERE post_id = #{postId}")
    int deletePostTreeholeHugs(@Param("postId") long postId);

    @Delete("DELETE FROM post_like WHERE post_id = #{postId}")
    int deletePostLikes(@Param("postId") long postId);

    @Delete("DELETE FROM post_comment WHERE post_id = #{postId}")
    int deletePostComments(@Param("postId") long postId);

    @Delete("DELETE FROM post_report WHERE post_id = #{postId}")
    int deletePostReports(@Param("postId") long postId);

    @Delete("DELETE FROM buddy_candidate_entity WHERE entity_type = 'post' AND entity_id = #{postId}")
    int deletePostCandidateEntities(@Param("postId") long postId);

    @Delete("DELETE FROM post WHERE author_id = #{userId}")
    int deleteAuthoredPosts(@Param("userId") long userId);

    @Delete("DELETE FROM team_profile WHERE user_id = #{userId}")
    int deleteTeamProfile(@Param("userId") long userId);

    @Select("""
            SELECT DISTINCT g.id
            FROM team_gap g
            JOIN team t ON t.id = g.team_id
            WHERE t.owner_id <> #{userId}
              AND (EXISTS (SELECT 1 FROM team_member tm WHERE tm.gap_id = g.id AND tm.user_id = #{userId})
                OR EXISTS (SELECT 1 FROM team_application ta WHERE ta.gap_id = g.id AND ta.user_id = #{userId}))
            """)
    List<Long> affectedOtherTeamGapIds(@Param("userId") long userId);

    @Delete("DELETE FROM team_member WHERE user_id = #{userId}")
    int deleteUserTeamMemberships(@Param("userId") long userId);

    @Delete("DELETE FROM team_application WHERE user_id = #{userId}")
    int deleteUserTeamApplications(@Param("userId") long userId);

    @Update("""
            UPDATE team_gap
            SET filled = (SELECT COUNT(*) FROM team_member WHERE gap_id = #{gapId} AND owner = FALSE),
                reserved = (SELECT COUNT(*) FROM team_application WHERE gap_id = #{gapId} AND status = 'invited'
                            AND (confirm_deadline IS NULL OR confirm_deadline > #{now})),
                updated_at = #{now}
            WHERE id = #{gapId}
            """)
    int recountTeamGap(@Param("gapId") long gapId, @Param("now") LocalDateTime now);

    @Select("SELECT id FROM team WHERE owner_id = #{userId}")
    List<Long> ownedTeamIds(@Param("userId") long userId);

    @Delete("DELETE FROM team_member WHERE team_id = #{teamId}")
    int deleteTeamMembersByTeam(@Param("teamId") long teamId);

    @Delete("DELETE FROM team_application WHERE team_id = #{teamId}")
    int deleteTeamApplicationsByTeam(@Param("teamId") long teamId);

    @Delete("DELETE FROM team_gap WHERE team_id = #{teamId}")
    int deleteTeamGapsByTeam(@Param("teamId") long teamId);

    @Delete("DELETE FROM team WHERE owner_id = #{userId}")
    int deleteOwnedTeams(@Param("userId") long userId);

    @Select("SELECT id FROM conversation WHERE user_low = #{userId} OR user_high = #{userId}")
    List<Long> userConversationIds(@Param("userId") long userId);

    @Delete("DELETE FROM chat_message WHERE conversation_id = #{conversationId}")
    int deleteMessagesByConversation(@Param("conversationId") long conversationId);

    @Delete("DELETE FROM icebreaker_card WHERE conversation_id = #{conversationId}")
    int deleteIcebreakersByConversation(@Param("conversationId") long conversationId);

    @Delete("DELETE FROM chat_message WHERE sender_id = #{userId}")
    int deleteMessagesBySender(@Param("userId") long userId);

    @Delete("DELETE FROM conversation WHERE user_low = #{userId} OR user_high = #{userId}")
    int deleteUserConversations(@Param("userId") long userId);

    @Delete("DELETE FROM blocklist WHERE blocker_id = #{userId} OR blocked_id = #{userId}")
    int deleteUserBlocks(@Param("userId") long userId);

    @Delete("DELETE FROM friend_request WHERE from_user_id = #{userId} OR to_user_id = #{userId}")
    int deleteUserFriendRequests(@Param("userId") long userId);

    @Delete("DELETE FROM friendship WHERE user_low = #{userId} OR user_high = #{userId}")
    int deleteUserFriendships(@Param("userId") long userId);

    @Delete("DELETE FROM chat_group_member WHERE user_id = #{userId}")
    int deleteUserChatGroupMembers(@Param("userId") long userId);

    @Delete("DELETE FROM chat_group WHERE owner_id = #{userId}")
    int deleteUserChatGroups(@Param("userId") long userId);

    @Delete("DELETE FROM info_favorite WHERE user_id = #{userId}")
    int deleteUserInfoFavorites(@Param("userId") long userId);

    @Delete("DELETE FROM workflow_notice WHERE user_id = #{userId}")
    int deleteUserWorkflowNotices(@Param("userId") long userId);

    @Delete("DELETE FROM workflow_audit WHERE actor_id = #{userId}")
    int deleteUserWorkflowAudits(@Param("userId") long userId);

    @Delete("<script>DELETE u FROM unilink_user u WHERE " + SCOPE + " AND u.id=#{id}</script>")
    int deleteUser(@Param("schoolId") long schoolId, @Param("id") long id);

    @Data
    class ModerationStatus {
        private LocalDateTime bannedUntil;
        private LocalDateTime mutedUntil;
        private String moderationNote;
    }

    @Data
    class AdminUserRow {
        private Long id;
        private Long schoolId;
        private String email;
        private String nickname;
        private String realName;
        private String identity;
        private String authStatus;
        private String role;
        private String college;
        private String major;
        private String grade;
        private String avatar;
        private LocalDateTime createdAt;
        private LocalDateTime bannedUntil;
        private LocalDateTime mutedUntil;
        private String moderationNote;
        private Boolean treeholeBanned;
        private Long messageCount;
        private Long postCount;
    }

    @Data
    class UserStatsRow {
        private Long total;
        private Long approved;
        private Long pending;
        private Long banned;
        private Long muted;
        private Long newThisWeek;
    }

    @Data
    class UserPostRow {
        private Long id;
        private String type;
        private String title;
        private String content;
        private LocalDateTime activityTime;
        private Boolean hidden;
        private String moderationReason;
        private LocalDateTime createdAt;
    }
}
