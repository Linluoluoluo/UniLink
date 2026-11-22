package com.unilink.server.mapper.map;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.unilink.server.entity.buddy.BuddyModels.Post;
import com.unilink.server.entity.map.MapModels.*;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface MapMapper extends BaseMapper<Post> {
    @Insert("INSERT INTO workflow_audit(id,school_id,actor_id,kind,ref_id,reason,before_value,after_value,created_at) VALUES(#{id},#{s},#{user},'membership',#{post},'成员主动退出', 'joined','left',#{now})")
    void recordExit(@Param("id")long id,@Param("s")long s,@Param("post")long post,@Param("user")long user,@Param("now")LocalDateTime now);
    @Update("UPDATE activity_response SET state='exited',updated_at=#{now} WHERE school_id=#{s} AND post_id=#{post} AND user_id=#{user} AND state='pending'")
    void closeResponses(@Param("s")long s,@Param("post")long post,@Param("user")long user,@Param("now")LocalDateTime now);
    @Update("UPDATE workflow_notice n JOIN activity_response r ON r.school_id=n.school_id AND r.change_id=n.ref_id AND r.user_id=n.user_id SET n.state='done',n.updated_at=#{now} WHERE r.school_id=#{s} AND r.post_id=#{post} AND r.user_id=#{user} AND n.kind IN ('change','transfer')")
    void closeTasks(@Param("s")long s,@Param("post")long post,@Param("user")long user,@Param("now")LocalDateTime now);

    String FILTER = """
        FROM post p
        WHERE p.school_id=#{schoolId} AND p.type='map' AND p.hidden=FALSE AND p.status!='ended'
        AND (p.visibility_mode='normal' OR (p.visibility_mode='capsule' AND p.capsule_visible_at&lt;=#{now}))
        <if test="mode == 'capsule'">AND p.visibility_mode='capsule'</if>
        <if test="tag != null and tag != ''">AND JSON_CONTAINS(p.tags, JSON_QUOTE(#{tag}))</if>
        """;

    @Select("<script>SELECT p.* " + FILTER + " ORDER BY p.created_at DESC,p.id DESC LIMIT #{limit} OFFSET #{offset}</script>")
    List<Post> posts(@Param("schoolId") Long schoolId, @Param("mode") String mode,
            @Param("tag") String tag, @Param("now") LocalDateTime now,
            @Param("offset") int offset, @Param("limit") int limit);

    @Select("<script>SELECT COUNT(*) " + FILTER + "</script>")
    long postCount(@Param("schoolId") Long schoolId, @Param("mode") String mode,
            @Param("tag") String tag, @Param("now") LocalDateTime now);

    @Select("SELECT * FROM post WHERE school_id=#{schoolId} AND id=#{id} AND type='map'")
    Post post(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("SELECT * FROM post WHERE school_id=#{schoolId} AND type='map' AND visibility_mode='capsule' AND status='locked' AND capsule_visible_at<=#{now}")
    List<Post> unlockDueCapsules(@Param("schoolId") Long schoolId, @Param("now") LocalDateTime now);

    @Update("UPDATE post SET status='visible',updated_at=#{now} WHERE school_id=#{schoolId} AND type='map' AND visibility_mode='capsule' AND status='locked' AND capsule_visible_at<=#{now}")
    int markCapsulesVisible(@Param("schoolId") Long schoolId, @Param("now") LocalDateTime now);

    @Select("SELECT * FROM post WHERE school_id=#{schoolId} AND author_id=#{userId} AND type='map' AND visibility_mode='capsule' AND capsule_visible_at BETWEEN #{since} AND #{now} ORDER BY capsule_visible_at")
    List<Post> unlockedSince(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("since") LocalDateTime since, @Param("now") LocalDateTime now);

    @Select("SELECT id,name,lng,lat FROM map_place WHERE school_id=#{schoolId} ORDER BY sort,id")
    List<Place> places(@Param("schoolId") Long schoolId);

    @Select("SELECT DISTINCT t FROM (SELECT college t FROM unilink_user WHERE school_id=#{schoolId} AND college IS NOT NULL AND college<>'' UNION SELECT academy FROM unilink_user WHERE school_id=#{schoolId} AND academy IS NOT NULL AND academy<>'' UNION SELECT major FROM unilink_user WHERE school_id=#{schoolId} AND major IS NOT NULL AND major<>'') x")
    List<String> tags(@Param("schoolId") Long schoolId);

    String REUNION_FILTER = """
        FROM post p JOIN unilink_user u ON u.id=p.author_id AND u.school_id=p.school_id
        WHERE p.school_id=#{schoolId} AND p.type='reunion' AND p.hidden=FALSE
        <if test="mode == 'active'">AND p.activity_time &gt; #{now} AND p.status IN ('recruiting','full')</if>
        <if test="mode == 'mine'">AND p.author_id=#{userId}</if>
        <if test="mode == 'participating'">AND EXISTS (SELECT 1 FROM post_member m WHERE m.school_id=#{schoolId} AND m.post_id=p.id AND m.user_id=#{userId} AND m.state='joined')</if>
        """;

    @Select("<script>SELECT p.* " + REUNION_FILTER + " ORDER BY p.activity_time DESC,p.id DESC LIMIT #{limit} OFFSET #{offset}</script>")
    List<Post> reunions(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("mode") String mode, @Param("now") LocalDateTime now,
            @Param("offset") int offset, @Param("limit") int limit);

    @Select("<script>SELECT COUNT(*) " + REUNION_FILTER + "</script>")
    long reunionCount(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("mode") String mode, @Param("now") LocalDateTime now);

    @Select("SELECT * FROM post WHERE school_id=#{schoolId} AND id=#{id} AND type='reunion'")
    Post reunion(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("SELECT * FROM post WHERE school_id=#{schoolId} AND id=#{id} AND type='reunion' FOR UPDATE")
    Post lockReunion(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("SELECT id,school_id,nickname,identity,auth_status FROM unilink_user WHERE school_id=#{schoolId} AND id=#{id}")
    Profile profile(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("SELECT m.user_id,u.nickname FROM post_member m JOIN unilink_user u ON u.id=m.user_id AND u.school_id=m.school_id WHERE m.school_id=#{schoolId} AND m.post_id=#{postId} AND m.state='joined' ORDER BY m.created_at,m.id")
    List<Member> members(@Param("schoolId") Long schoolId, @Param("postId") Long postId);

    @Insert("INSERT INTO post_member(id,school_id,post_id,user_id,created_at) VALUES(#{id},#{schoolId},#{postId},#{userId},#{now}) ON DUPLICATE KEY UPDATE state='joined',exit_reason=NULL,created_at=VALUES(created_at)")
    int addMember(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("postId") Long postId,
            @Param("userId") Long userId, @Param("now") LocalDateTime now);

    @Update("UPDATE post_member SET state='left',exit_reason='voluntary' WHERE school_id=#{schoolId} AND post_id=#{postId} AND user_id=#{userId} AND state='joined'")
    int removeMember(@Param("schoolId") Long schoolId, @Param("postId") Long postId, @Param("userId") Long userId);

    @Update("UPDATE post SET joined_count=#{count},status=#{status},updated_at=#{now} WHERE school_id=#{schoolId} AND id=#{id} AND type='reunion'")
    int membership(@Param("schoolId") Long schoolId, @Param("id") Long id, @Param("count") int count,
            @Param("status") String status, @Param("now") LocalDateTime now);

    @Select("SELECT id,nickname,real_name,email,identity,graduation_year,auth_status FROM unilink_user WHERE school_id=#{schoolId} ORDER BY id LIMIT #{limit} OFFSET #{offset}")
    List<AlumniUser> users(@Param("schoolId") Long schoolId, @Param("offset") int offset, @Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM unilink_user WHERE school_id=#{schoolId}")
    long userCount(@Param("schoolId") Long schoolId);

    @Select("SELECT id,nickname,real_name,email,identity,graduation_year,auth_status FROM unilink_user WHERE school_id=#{schoolId} AND id=#{id}")
    AlumniUser user(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Update("UPDATE unilink_user SET identity=#{identity},graduation_year=#{year},updated_at=#{now} WHERE school_id=#{schoolId} AND id=#{id}")
    int updateIdentity(@Param("schoolId") Long schoolId, @Param("id") Long id,
            @Param("identity") String identity, @Param("year") Integer year, @Param("now") LocalDateTime now);

    @Update("UPDATE unilink_user SET identity='alumni',updated_at=#{now} WHERE school_id=#{schoolId} AND identity='student' AND graduation_year=#{year}")
    int graduate(@Param("schoolId") Long schoolId, @Param("year") int year, @Param("now") LocalDateTime now);
}
