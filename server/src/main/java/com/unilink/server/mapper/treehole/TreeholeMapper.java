package com.unilink.server.mapper.treehole;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.unilink.server.entity.buddy.BuddyModels.Post;
import com.unilink.server.entity.treehole.TreeholeModels.*;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface TreeholeMapper extends BaseMapper<Post> {
    @Select("SELECT treehole_banned FROM unilink_user WHERE school_id=#{s} AND id=#{user}")
    Boolean banned(@Param("s") long s,@Param("user") long user);
    @Update("UPDATE post_report SET resolved_by=#{actor} WHERE school_id=#{s} AND id=#{id}")
    void resolvedBy(@Param("s") long s,@Param("id") long id,@Param("actor") long actor);

    /** 红线：树洞 feed 不 join unilink_user，任何查询不得带真实身份字段 */
    String FEED_FILTER = "FROM post p WHERE p.school_id=#{schoolId} AND p.type='treehole' AND p.hidden=FALSE"
            + "<if test=\"topic != null and topic != ''\"> AND p.topic=#{topic}</if>";

    @Select("<script>SELECT p.id,p.anonymous_nickname,p.content,p.hug_count,p.hidden,p.created_at,p.topic,p.comment_count,p.images "
            + FEED_FILTER
            + "<choose><when test=\"sort == 'hot'\"> ORDER BY (p.hug_count + p.comment_count * 2) DESC,p.created_at DESC,p.id DESC</when>"
            + "<when test=\"sort == 'replied'\"> ORDER BY COALESCE(p.last_commented_at,p.created_at) DESC,p.id DESC</when>"
            + "<otherwise> ORDER BY p.created_at DESC,p.id DESC</otherwise></choose>"
            + " LIMIT #{limit} OFFSET #{offset}</script>")
    List<TreeholeRow> feed(@Param("schoolId") Long schoolId, @Param("topic") String topic, @Param("sort") String sort,
            @Param("offset") int offset, @Param("limit") int limit);

    @Select("<script>SELECT COUNT(*) " + FEED_FILTER + "</script>")
    long feedCount(@Param("schoolId") Long schoolId, @Param("topic") String topic);

    @Select("SELECT * FROM post WHERE school_id=#{schoolId} AND id=#{id} AND type='treehole'")
    Post post(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("<script>SELECT post_id FROM treehole_hug WHERE school_id=#{schoolId} AND user_id=#{userId}"
            + " AND post_id IN <foreach collection='postIds' item='pid' open='(' separator=',' close=')'>#{pid}</foreach></script>")
    List<Long> huggedPostIds(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("postIds") List<Long> postIds);

    @Select("SELECT COUNT(*) FROM treehole_hug WHERE school_id=#{schoolId} AND user_id=#{userId} AND post_id=#{postId}")
    int hugged(@Param("schoolId") Long schoolId, @Param("userId") Long userId, @Param("postId") Long postId);

    /** 幂等由 service 层「先查后插 + 唯一键兜底」保证，普通 INSERT 即可（ODKU 的返回行数在 found-rows 语义下不可靠） */
    @Insert("INSERT INTO treehole_hug(id,school_id,post_id,user_id,created_at) VALUES(#{id},#{schoolId},#{postId},#{userId},#{now})")
    int insertHug(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("postId") Long postId,
            @Param("userId") Long userId, @Param("now") LocalDateTime now);

    @Delete("DELETE FROM treehole_hug WHERE school_id=#{schoolId} AND post_id=#{postId} AND user_id=#{userId}")
    int deleteHug(@Param("schoolId") Long schoolId, @Param("postId") Long postId, @Param("userId") Long userId);

    @Update("UPDATE post SET hug_count=hug_count+1,updated_at=#{now} WHERE school_id=#{schoolId} AND id=#{id} AND type='treehole'")
    int incHug(@Param("schoolId") Long schoolId, @Param("id") Long id, @Param("now") LocalDateTime now);

    @Update("UPDATE post SET hug_count=GREATEST(hug_count-1,0),updated_at=#{now} WHERE school_id=#{schoolId} AND id=#{id} AND type='treehole'")
    int decHug(@Param("schoolId") Long schoolId, @Param("id") Long id, @Param("now") LocalDateTime now);

    @Select("SELECT COUNT(*) FROM post_report WHERE post_id=#{postId} AND comment_id IS NULL AND reporter_id=#{reporterId} AND status='pending'")
    int pendingReport(@Param("postId") Long postId, @Param("reporterId") Long reporterId);

    @Select("SELECT COUNT(*) FROM post_report WHERE comment_id=#{commentId} AND reporter_id=#{reporterId} AND status='pending'")
    int pendingCommentReport(@Param("commentId") Long commentId, @Param("reporterId") Long reporterId);

    @Insert("INSERT INTO post_report(id,school_id,post_id,comment_id,reporter_id,reason,status,created_at,updated_at)"
            + " VALUES(#{id},#{schoolId},#{postId},#{commentId},#{reporterId},#{reason},'pending',#{now},#{now})")
    int insertCommentReport(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("postId") Long postId,
            @Param("commentId") Long commentId, @Param("reporterId") Long reporterId, @Param("reason") String reason,
            @Param("now") LocalDateTime now);

    @Insert("INSERT INTO post_report(id,school_id,post_id,reporter_id,reason,status,created_at,updated_at)"
            + " VALUES(#{id},#{schoolId},#{postId},#{reporterId},#{reason},'pending',#{now},#{now})")
    int insertReport(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("postId") Long postId,
            @Param("reporterId") Long reporterId, @Param("reason") String reason, @Param("now") LocalDateTime now);

    @Select("<script>SELECT r.id,r.post_id,r.comment_id,r.reporter_id,u.nickname reporter_nickname,p.anonymous_nickname,"
            + "r.reason,r.status,r.action,r.note,r.created_at,"
            + "c.content comment_content,c.anonymous_name comment_anonymous_name,c.hidden comment_hidden,"
            + "c.created_at comment_created_at,c.author_id comment_author_id,cu.nickname comment_author_nickname,"
            + "cu.email comment_author_email,"
            + "p.content post_content,p.images post_images,p.topic post_topic,p.hidden post_hidden,p.moderation_reason post_moderation_reason,"
            + "p.created_at post_created_at,p.author_id post_author_id,au.nickname post_author_nickname,"
            + "au.email post_author_email,"
            + "(SELECT COUNT(*) FROM post_report rr WHERE rr.school_id=r.school_id AND rr.post_id=r.post_id"
            + " AND rr.comment_id &lt;=&gt; r.comment_id) report_count"
            + " FROM post_report r"
            + " JOIN unilink_user u ON u.id=r.reporter_id AND u.school_id=r.school_id"
            + " LEFT JOIN post p ON p.id=r.post_id AND p.school_id=r.school_id"
            + " LEFT JOIN unilink_user au ON au.id=p.author_id AND au.school_id=p.school_id"
            + " LEFT JOIN post_comment c ON c.id=r.comment_id AND c.school_id=r.school_id"
            + " LEFT JOIN unilink_user cu ON cu.id=c.author_id AND cu.school_id=c.school_id"
            + " WHERE r.school_id=#{schoolId}"
            + "<if test=\"status != null and status != ''\"> AND r.status=#{status}</if>"
            + " ORDER BY r.created_at,r.id LIMIT #{limit} OFFSET #{offset}</script>")
    List<ReportRow> reports(@Param("schoolId") Long schoolId, @Param("status") String status,
            @Param("offset") int offset, @Param("limit") int limit);

    @Select("<script>SELECT COUNT(*) FROM post_report WHERE school_id=#{schoolId}"
            + "<if test=\"status != null and status != ''\"> AND status=#{status}</if></script>")
    long reportCount(@Param("schoolId") Long schoolId, @Param("status") String status);

    @Select("SELECT * FROM post_report WHERE school_id=#{schoolId} AND id=#{id} FOR UPDATE")
    ReportRow lockReport(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Update("UPDATE post_report SET status='handled',action=#{action},note=#{note},updated_at=#{now}"
            + " WHERE school_id=#{schoolId} AND id=#{id} AND status='pending'")
    int resolveReport(@Param("schoolId") Long schoolId, @Param("id") Long id,
            @Param("action") String action, @Param("note") String note, @Param("now") LocalDateTime now);

    @Select("SELECT p.id,p.author_id,u.nickname author_nickname,u.email author_email,p.anonymous_nickname,"
            + "p.content,p.hug_count,p.hidden,p.moderation_reason,p.created_at,p.topic,p.comment_count,p.images FROM post p"
            + " JOIN unilink_user u ON u.id=p.author_id AND u.school_id=p.school_id"
            + " WHERE p.school_id=#{schoolId} AND p.type='treehole'"
            + " ORDER BY p.created_at DESC,p.id DESC LIMIT #{limit} OFFSET #{offset}")
    List<AdminPostRow> adminPosts(@Param("schoolId") Long schoolId,
            @Param("offset") int offset, @Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM post WHERE school_id=#{schoolId} AND type='treehole'")
    long adminPostCount(@Param("schoolId") Long schoolId);

    @Update("UPDATE post SET hidden=TRUE,moderation_reason=#{reason},updated_at=#{now}"
            + " WHERE school_id=#{schoolId} AND id=#{id} AND type='treehole'")
    int hidePost(@Param("schoolId") Long schoolId, @Param("id") Long id,
            @Param("reason") String reason, @Param("now") LocalDateTime now);

    @Update("UPDATE unilink_user SET treehole_banned=TRUE,updated_at=#{now} WHERE school_id=#{schoolId} AND id=#{userId}")
    int updateBan(@Param("schoolId") Long schoolId, @Param("userId") Long userId, @Param("now") LocalDateTime now);
}
