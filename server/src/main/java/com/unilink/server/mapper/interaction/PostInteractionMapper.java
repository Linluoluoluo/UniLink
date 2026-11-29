package com.unilink.server.mapper.interaction;

import com.unilink.server.entity.buddy.BuddyModels.Post;
import com.unilink.server.entity.interaction.InteractionModels.*;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

/** 统一帖子底座上的互动：评论（树洞匿名 / 地图帖实名）与点赞，均按 schoolId 隔离 */
@Mapper
public interface PostInteractionMapper {
    @Select("SELECT * FROM post WHERE school_id=#{schoolId} AND id=#{id} AND type=#{type} FOR UPDATE")
    Post lockPost(@Param("schoolId") Long schoolId, @Param("id") Long id, @Param("type") String type);

    @Select("SELECT id,post_id,author_id,anonymous_name,hidden FROM post_comment WHERE school_id=#{schoolId} AND id=#{id}")
    CommentRef comment(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("SELECT anonymous_name FROM post_comment WHERE school_id=#{schoolId} AND post_id=#{postId}"
            + " AND author_id=#{authorId} AND anonymous_name IS NOT NULL ORDER BY created_at,id LIMIT 1")
    String existingAnonymousName(@Param("schoolId") Long schoolId, @Param("postId") Long postId,
            @Param("authorId") Long authorId);

    @Select("SELECT COUNT(DISTINCT author_id) FROM post_comment WHERE school_id=#{schoolId} AND post_id=#{postId}"
            + " AND author_id<>#{hostId}")
    int guestCommenters(@Param("schoolId") Long schoolId, @Param("postId") Long postId, @Param("hostId") Long hostId);

    @Insert("INSERT INTO post_comment(id,school_id,post_id,author_id,content,anonymous_name,reply_to_name,hidden,created_at)"
            + " VALUES(#{id},#{schoolId},#{postId},#{authorId},#{content},#{anonymousName},#{replyToName},FALSE,#{now})")
    int insertComment(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("postId") Long postId,
            @Param("authorId") Long authorId, @Param("content") String content,
            @Param("anonymousName") String anonymousName, @Param("replyToName") String replyToName,
            @Param("now") LocalDateTime now);

    @Update("UPDATE post SET comment_count=comment_count+1,last_commented_at=#{now},updated_at=#{now}"
            + " WHERE school_id=#{schoolId} AND id=#{postId}")
    int incComment(@Param("schoolId") Long schoolId, @Param("postId") Long postId, @Param("now") LocalDateTime now);

    @Update("UPDATE post SET comment_count=GREATEST(comment_count-1,0),updated_at=#{now}"
            + " WHERE school_id=#{schoolId} AND id=#{postId}")
    int decComment(@Param("schoolId") Long schoolId, @Param("postId") Long postId, @Param("now") LocalDateTime now);

    /** 红线：树洞评论查询不 join unilink_user，只以布尔值告知「是否本人」 */
    @Select("SELECT c.id,c.content,c.anonymous_name,c.reply_to_name,(c.author_id=#{viewerId}) AS mine,c.created_at"
            + " FROM post_comment c WHERE c.school_id=#{schoolId} AND c.post_id=#{postId} AND c.hidden=FALSE"
            + " ORDER BY c.created_at,c.id LIMIT 200")
    List<AnonymousCommentRow> anonymousComments(@Param("schoolId") Long schoolId, @Param("postId") Long postId,
            @Param("viewerId") Long viewerId);

    @Select("SELECT c.id,u.nickname,c.content,c.reply_to_name,(c.author_id=#{viewerId}) AS mine,c.created_at"
            + " FROM post_comment c JOIN unilink_user u ON u.id=c.author_id AND u.school_id=c.school_id"
            + " WHERE c.school_id=#{schoolId} AND c.post_id=#{postId} AND c.hidden=FALSE"
            + " ORDER BY c.created_at,c.id LIMIT 200")
    List<NamedCommentRow> namedComments(@Param("schoolId") Long schoolId, @Param("postId") Long postId,
            @Param("viewerId") Long viewerId);

    @Select("SELECT c.id,c.post_id,c.author_id,u.nickname author_nickname,u.email author_email,c.anonymous_name,"
            + "c.content,c.hidden,c.created_at FROM post_comment c"
            + " JOIN unilink_user u ON u.id=c.author_id AND u.school_id=c.school_id"
            + " WHERE c.school_id=#{schoolId} AND c.post_id=#{postId} ORDER BY c.created_at,c.id")
    List<AdminCommentRow> adminComments(@Param("schoolId") Long schoolId, @Param("postId") Long postId);

    @Update("UPDATE post_comment SET hidden=TRUE WHERE school_id=#{schoolId} AND id=#{id} AND hidden=FALSE")
    int hideComment(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("SELECT COUNT(*) FROM post_like WHERE school_id=#{schoolId} AND user_id=#{userId} AND post_id=#{postId}")
    int liked(@Param("schoolId") Long schoolId, @Param("userId") Long userId, @Param("postId") Long postId);

    @Select("<script>SELECT post_id FROM post_like WHERE school_id=#{schoolId} AND user_id=#{userId}"
            + " AND post_id IN <foreach collection='postIds' item='pid' open='(' separator=',' close=')'>#{pid}</foreach></script>")
    List<Long> likedPostIds(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("postIds") List<Long> postIds);

    @Insert("INSERT INTO post_like(id,school_id,post_id,user_id,created_at) VALUES(#{id},#{schoolId},#{postId},#{userId},#{now})")
    int insertLike(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("postId") Long postId,
            @Param("userId") Long userId, @Param("now") LocalDateTime now);

    @Delete("DELETE FROM post_like WHERE school_id=#{schoolId} AND post_id=#{postId} AND user_id=#{userId}")
    int deleteLike(@Param("schoolId") Long schoolId, @Param("postId") Long postId, @Param("userId") Long userId);

    @Update("UPDATE post SET like_count=like_count+1,updated_at=#{now} WHERE school_id=#{schoolId} AND id=#{postId}")
    int incLike(@Param("schoolId") Long schoolId, @Param("postId") Long postId, @Param("now") LocalDateTime now);

    @Update("UPDATE post SET like_count=GREATEST(like_count-1,0),updated_at=#{now} WHERE school_id=#{schoolId} AND id=#{postId}")
    int decLike(@Param("schoolId") Long schoolId, @Param("postId") Long postId, @Param("now") LocalDateTime now);

    @Select("<script>SELECT id user_id,nickname FROM unilink_user WHERE school_id=#{schoolId}"
            + " AND id IN <foreach collection='ids' item='uid' open='(' separator=',' close=')'>#{uid}</foreach></script>")
    List<AuthorName> nicknames(@Param("schoolId") Long schoolId, @Param("ids") List<Long> ids);
}
