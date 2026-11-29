package com.unilink.server.mapper.buddy;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.unilink.server.entity.buddy.BuddyModels.*;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface BuddyMapper extends BaseMapper<Post> {
    @Insert("INSERT INTO workflow_audit(id,school_id,actor_id,kind,ref_id,reason,before_value,after_value,created_at) VALUES(#{id},#{s},#{user},'membership',#{post},'成员主动退出', 'joined','left',#{now})")
    void recordExit(@Param("id")long id,@Param("s")long s,@Param("post")long post,@Param("user")long user,@Param("now")LocalDateTime now);
    @Update("UPDATE activity_response SET state='exited',updated_at=#{now} WHERE school_id=#{s} AND post_id=#{post} AND user_id=#{user} AND state='pending'")
    void closeResponses(@Param("s")long s,@Param("post")long post,@Param("user")long user,@Param("now")LocalDateTime now);
    @Update("UPDATE workflow_notice n JOIN activity_response r ON r.school_id=n.school_id AND r.change_id=n.ref_id AND r.user_id=n.user_id SET n.state='done',n.updated_at=#{now} WHERE r.school_id=#{s} AND r.post_id=#{post} AND r.user_id=#{user} AND n.kind IN ('change','transfer')")
    void closeTasks(@Param("s")long s,@Param("post")long post,@Param("user")long user,@Param("now")LocalDateTime now);

    String FILTER = """
        FROM post p JOIN unilink_user u ON u.id=p.author_id AND u.school_id=p.school_id
        WHERE p.school_id=#{schoolId} AND p.type='buddy'
        <if test="category != null and category != ''">AND p.category=#{category}</if>
        <if test="mode != 'admin'">AND p.hidden=FALSE</if>
        <if test="mode == 'active'">AND p.activity_time &gt; #{now} AND p.status IN ('recruiting','full')</if>
        <if test="mode == 'mine'">AND p.author_id=#{userId}</if>
        <if test="mode == 'participating'">AND EXISTS (SELECT 1 FROM post_member m WHERE m.school_id=#{schoolId} AND m.post_id=p.id AND m.user_id=#{userId} AND m.state='joined')</if>
        """;

    @Select("<script>SELECT p.* " + FILTER + " ORDER BY p.activity_time DESC, p.id DESC LIMIT #{limit} OFFSET #{offset}</script>")
    List<Post> posts(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("mode") String mode, @Param("category") String category,
            @Param("now") LocalDateTime now, @Param("offset") int offset, @Param("limit") int limit);

    @Select("<script>SELECT COUNT(*) " + FILTER + "</script>")
    long postCount(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("mode") String mode, @Param("category") String category, @Param("now") LocalDateTime now);

    @Select("SELECT * FROM post WHERE school_id=#{schoolId} AND id=#{id} AND type='buddy'")
    Post post(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("SELECT * FROM post WHERE school_id=#{schoolId} AND id=#{id} AND type='buddy' FOR UPDATE")
    Post lockPost(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("SELECT id,school_id,nickname,identity,auth_status FROM unilink_user WHERE school_id=#{schoolId} AND id=#{id}")
    Profile profile(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("SELECT m.user_id,u.nickname FROM post_member m JOIN unilink_user u ON u.id=m.user_id AND u.school_id=m.school_id WHERE m.school_id=#{schoolId} AND m.post_id=#{postId} AND m.state='joined' ORDER BY m.created_at,m.id")
    List<Member> members(@Param("schoolId") Long schoolId, @Param("postId") Long postId);

    @Insert("INSERT INTO post_member(id,school_id,post_id,user_id,created_at) VALUES(#{id},#{schoolId},#{postId},#{userId},#{now}) ON DUPLICATE KEY UPDATE state='joined',exit_reason=NULL,created_at=VALUES(created_at)")
    int addMember(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("postId") Long postId,
            @Param("userId") Long userId, @Param("now") LocalDateTime now);

    @Update("UPDATE post_member SET state='left',exit_reason='voluntary' WHERE school_id=#{schoolId} AND post_id=#{postId} AND user_id=#{userId} AND state='joined'")
    int removeMember(@Param("schoolId") Long schoolId, @Param("postId") Long postId, @Param("userId") Long userId);

    @Update("UPDATE post SET joined_count=#{count},status=#{status},updated_at=#{now} WHERE school_id=#{schoolId} AND id=#{id} AND type='buddy'")
    int membership(@Param("schoolId") Long schoolId, @Param("id") Long id, @Param("count") int count,
            @Param("status") String status, @Param("now") LocalDateTime now);

    @Update("UPDATE post SET hidden=#{hidden},moderation_reason=#{reason},updated_at=#{now} WHERE school_id=#{schoolId} AND id=#{id} AND type='buddy'")
    int moderate(@Param("schoolId") Long schoolId, @Param("id") Long id, @Param("hidden") boolean hidden,
            @Param("reason") String reason, @Param("now") LocalDateTime now);

    @Update("UPDATE post SET status='ongoing',updated_at=#{now} WHERE school_id=#{schoolId} AND type IN ('buddy','reunion') AND status IN ('recruiting','full') AND activity_time<=#{now} AND activity_end_time>#{now}")
    int startActivities(@Param("schoolId") Long schoolId,@Param("now") LocalDateTime now);

    @Update("UPDATE post SET status='ended',updated_at=#{now} WHERE school_id=#{schoolId} AND type IN ('buddy','reunion') AND status IN ('recruiting','full','ongoing') AND COALESCE(activity_end_time,activity_time) <= #{now}")
    int expireActivities(@Param("schoolId") Long schoolId, @Param("now") LocalDateTime now);

    @Update("UPDATE post SET status='ended',updated_at=#{now} WHERE school_id=#{schoolId} AND type='map' AND status!='ended' AND expires_at <= #{now}")
    int fadePosts(@Param("schoolId") Long schoolId, @Param("now") LocalDateTime now);
}
