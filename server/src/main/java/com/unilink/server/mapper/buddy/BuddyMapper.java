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

    @Select("<script>SELECT p.* " + FILTER + " ORDER BY (GREATEST(u.success_count-u.no_show_count,0) &gt;= 10) DESC, p.activity_time DESC, p.id DESC LIMIT #{limit} OFFSET #{offset}</script>")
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

    @Select("SELECT id,school_id,nickname,identity,auth_status,success_count,no_show_count,exempt_used,exempt_month FROM unilink_user WHERE school_id=#{schoolId} AND id=#{id}")
    Profile profile(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("SELECT id,school_id,nickname,identity,auth_status,success_count,no_show_count,exempt_used,exempt_month FROM unilink_user WHERE school_id=#{schoolId} AND id=#{id} FOR UPDATE")
    Profile lockProfile(@Param("schoolId") Long schoolId, @Param("id") Long id);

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

    @Select("SELECT target_id,marker_id,result FROM punctuality_vote WHERE school_id=#{schoolId} AND post_id=#{postId}")
    List<Vote> votes(@Param("schoolId") Long schoolId, @Param("postId") Long postId);

    @Insert("INSERT INTO punctuality_vote(id,school_id,post_id,target_id,marker_id,result,created_at) VALUES(#{id},#{schoolId},#{postId},#{targetId},#{markerId},#{result},#{now})")
    int vote(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("postId") Long postId,
            @Param("targetId") Long targetId, @Param("markerId") Long markerId,
            @Param("result") String result, @Param("now") LocalDateTime now);

    @Select("SELECT * FROM punctuality_record WHERE school_id=#{schoolId} AND post_id=#{postId} AND user_id=#{userId}")
    Outcome outcome(@Param("schoolId") Long schoolId, @Param("postId") Long postId, @Param("userId") Long userId);

    @Insert("INSERT INTO punctuality_record(id,school_id,post_id,user_id,result,created_at,updated_at) VALUES(#{id},#{schoolId},#{postId},#{userId},#{result},#{createdAt},#{updatedAt})")
    int insertOutcome(Outcome outcome);

    @Update("UPDATE punctuality_record SET result=#{result},updated_at=#{updatedAt} WHERE school_id=#{schoolId} AND id=#{id}")
    int updateOutcome(Outcome outcome);

    @Update("UPDATE unilink_user SET success_count=#{successCount},no_show_count=#{noShowCount},exempt_used=#{exemptUsed},exempt_month=#{exemptMonth},updated_at=#{now} WHERE school_id=#{schoolId} AND id=#{id}")
    int counters(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("successCount") int successCount,
            @Param("noShowCount") int noShowCount, @Param("exemptUsed") boolean exemptUsed,
            @Param("exemptMonth") String exemptMonth, @Param("now") LocalDateTime now);

    @Insert("INSERT INTO punctuality_notice(id,school_id,user_id,post_id,message,created_at) VALUES(#{id},#{schoolId},#{userId},#{postId},'已使用本月请假豁免',#{now})")
    int notifyExempt(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("postId") Long postId, @Param("now") LocalDateTime now);

    @Select("SELECT id,message,created_at FROM punctuality_notice WHERE school_id=#{schoolId} AND user_id=#{userId} AND read_at IS NULL ORDER BY created_at DESC LIMIT 50")
    List<Notice> notices(@Param("schoolId") Long schoolId, @Param("userId") Long userId);

    @Update("UPDATE punctuality_notice SET read_at=#{now} WHERE school_id=#{schoolId} AND user_id=#{userId} AND id=#{id} AND read_at IS NULL")
    int readNotice(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("id") Long id, @Param("now") LocalDateTime now);

    @Select("SELECT id,school_id,nickname,identity,auth_status,success_count,no_show_count,exempt_used,exempt_month FROM unilink_user WHERE school_id=#{schoolId} ORDER BY success_count-no_show_count DESC,id LIMIT #{limit} OFFSET #{offset}")
    List<Profile> profiles(@Param("schoolId") Long schoolId, @Param("offset") int offset, @Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM unilink_user WHERE school_id=#{schoolId}")
    long profileCount(@Param("schoolId") Long schoolId);

    @Select("SELECT r.*,u.nickname,p.title FROM punctuality_record r JOIN unilink_user u ON u.id=r.user_id AND u.school_id=r.school_id JOIN post p ON p.id=r.post_id AND p.school_id=r.school_id WHERE r.school_id=#{schoolId} ORDER BY r.updated_at DESC,r.id DESC LIMIT #{limit} OFFSET #{offset}")
    List<Outcome> outcomes(@Param("schoolId") Long schoolId, @Param("offset") int offset, @Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM punctuality_record WHERE school_id=#{schoolId}")
    long outcomeCount(@Param("schoolId") Long schoolId);

    @Select("SELECT v.target_id,t.nickname target_nickname,v.marker_id,m.nickname marker_nickname,v.result,v.created_at FROM punctuality_vote v JOIN unilink_user t ON t.id=v.target_id AND t.school_id=v.school_id JOIN unilink_user m ON m.id=v.marker_id AND m.school_id=v.school_id WHERE v.school_id=#{schoolId} AND v.post_id=#{postId} ORDER BY v.created_at,v.id")
    List<AuditVote> auditVotes(@Param("schoolId") Long schoolId,@Param("postId") Long postId);

    @Update("UPDATE post SET status='ongoing',updated_at=#{now} WHERE school_id=#{schoolId} AND type IN ('buddy','reunion') AND status IN ('recruiting','full') AND activity_time<=#{now} AND activity_end_time>#{now}")
    int startActivities(@Param("schoolId") Long schoolId,@Param("now") LocalDateTime now);

    @Update("UPDATE post SET status='ended',updated_at=#{now} WHERE school_id=#{schoolId} AND type IN ('buddy','reunion') AND status IN ('recruiting','full','ongoing') AND COALESCE(activity_end_time,activity_time) <= #{now}")
    int expireActivities(@Param("schoolId") Long schoolId, @Param("now") LocalDateTime now);

    @Update("UPDATE post SET status='ended',updated_at=#{now} WHERE school_id=#{schoolId} AND type='map' AND status!='ended' AND expires_at <= #{now}")
    int fadePosts(@Param("schoolId") Long schoolId, @Param("now") LocalDateTime now);

    @Update("UPDATE unilink_user SET exempt_used=FALSE,exempt_month=#{month},updated_at=#{now} WHERE school_id=#{schoolId} AND (exempt_month IS NULL OR exempt_month!=#{month})")
    int resetMonth(@Param("schoolId") Long schoolId, @Param("month") String month, @Param("now") LocalDateTime now);

    @Update("UPDATE punctuality_record r JOIN post p ON p.id=r.post_id AND p.school_id=r.school_id SET r.result='abandoned',r.updated_at=#{now} WHERE r.school_id=#{schoolId} AND r.result='pending' AND NOT EXISTS(SELECT 1 FROM attendance_report ar WHERE ar.school_id=r.school_id AND ar.post_id=r.post_id AND ar.target_id=r.user_id AND ar.state IN ('pending','disputed')) AND COALESCE(p.activity_end_time,p.activity_time) <= #{deadline}")
    int abandon(@Param("schoolId") Long schoolId, @Param("deadline") LocalDateTime deadline, @Param("now") LocalDateTime now);
}
