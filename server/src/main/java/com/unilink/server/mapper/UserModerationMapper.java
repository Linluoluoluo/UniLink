package com.unilink.server.mapper;

import com.unilink.server.entity.chat.ChatModels.AdminConversationRow;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;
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
