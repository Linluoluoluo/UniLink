package com.unilink.server.mapper.activity;

import com.unilink.server.entity.activity.ActivityModels.*;
import com.unilink.server.entity.buddy.BuddyModels.Post;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface ActivityMapper {
    @Select("SELECT * FROM post WHERE school_id=#{s} AND id=#{id} AND type IN ('buddy','reunion') FOR UPDATE")
    Post lock(@Param("s") long school, @Param("id") long id);
    @Select("SELECT user_id FROM post_member WHERE school_id=#{s} AND post_id=#{id} AND state='joined' ORDER BY user_id")
    List<Long> members(@Param("s") long school, @Param("id") long id);
    @Update("UPDATE post SET activity_time=#{c.newTime},activity_end_time=#{c.newEndTime},location_text=#{c.newLocation},activity_version=#{c.version},updated_at=#{now} WHERE school_id=#{c.schoolId} AND id=#{c.postId}")
    void update(@Param("c") Change change, @Param("now") LocalDateTime now);
    @Update("UPDATE post SET status='cancelled',updated_at=#{now} WHERE school_id=#{s} AND id=#{id}")
    void cancel(@Param("s") long s,@Param("id") long id,@Param("now") LocalDateTime now);
    @Update("UPDATE post SET author_id=#{user},updated_at=#{now} WHERE school_id=#{s} AND id=#{id}")
    void owner(@Param("s") long s,@Param("id") long id,@Param("user") long user,@Param("now") LocalDateTime now);
    @Update("UPDATE post_member SET state='left',exit_reason=#{reason} WHERE school_id=#{s} AND post_id=#{post} AND user_id=#{user} AND state='joined'")
    int leave(@Param("s") long s,@Param("post") long post,@Param("user") long user,@Param("reason") String reason);
    @Update("UPDATE post SET joined_count=GREATEST(joined_count-1,0),status=CASE WHEN status='full' THEN 'recruiting' ELSE status END,updated_at=#{now} WHERE school_id=#{s} AND id=#{id}")
    void decrement(@Param("s") long s,@Param("id") long id,@Param("now") LocalDateTime now);
    @Update("UPDATE activity_response SET state='exited',updated_at=#{now} WHERE school_id=#{s} AND post_id=#{post} AND user_id=#{user} AND state='pending'")
    void closeMemberResponses(@Param("s") long s,@Param("post") long post,@Param("user") long user,@Param("now") LocalDateTime now);
    @Update("UPDATE workflow_notice n JOIN activity_response r ON r.school_id=n.school_id AND r.change_id=n.ref_id AND r.user_id=n.user_id SET n.state='done',n.updated_at=#{now} WHERE r.school_id=#{s} AND r.post_id=#{post} AND r.user_id=#{user} AND n.kind IN ('change','transfer')")
    void closeMemberTasks(@Param("s") long s,@Param("post") long post,@Param("user") long user,@Param("now") LocalDateTime now);
    @Insert("INSERT INTO activity_change(id,school_id,post_id,version,kind,target_user_id,old_time,new_time,old_end_time,new_end_time,old_location,new_location,reason,deadline,created_by,created_at) VALUES(#{c.id},#{c.schoolId},#{c.postId},#{c.version},#{c.kind},#{c.targetUserId},#{c.oldTime},#{c.newTime},#{c.oldEndTime},#{c.newEndTime},#{c.oldLocation},#{c.newLocation},#{c.reason},#{c.deadline},#{c.createdBy},#{now})")
    void insert(@Param("c") Change c,@Param("now") LocalDateTime now);
    @Insert("INSERT INTO activity_response(id,school_id,change_id,post_id,user_id,updated_at) VALUES(#{id},#{s},#{change},#{post},#{user},#{now})")
    void response(@Param("id") long id,@Param("s") long s,@Param("change") long change,@Param("post") long post,@Param("user") long user,@Param("now") LocalDateTime now);
    @Select("SELECT c.*,p.title,u.nickname applicant_nickname FROM activity_change c JOIN post p ON p.id=c.post_id AND p.school_id=c.school_id LEFT JOIN unilink_user u ON u.id=c.created_by AND u.school_id=c.school_id WHERE c.school_id=#{s} AND c.id=#{id}")
    Change change(@Param("s") long s,@Param("id") long id);
    @Select("SELECT c.*,u.nickname applicant_nickname FROM activity_change c JOIN unilink_user u ON u.id=c.created_by AND u.school_id=c.school_id WHERE c.school_id=#{s} AND c.post_id=#{post} AND c.kind='leave_request' AND c.state='pending' ORDER BY c.created_at,c.id")
    List<Change> pendingLeaveRequests(@Param("s") long s,@Param("post") long post);
    @Select("SELECT * FROM activity_response WHERE school_id=#{s} AND change_id=#{id} AND user_id=#{user}")
    Response responseOf(@Param("s") long s,@Param("id") long id,@Param("user") long user);
    @Update("UPDATE activity_response SET state=#{state},updated_at=#{now} WHERE school_id=#{s} AND change_id=#{id} AND user_id=#{user} AND state='pending'")
    void respond(@Param("s") long s,@Param("id") long id,@Param("user") long user,@Param("state") String state,@Param("now") LocalDateTime now);
    @Update("UPDATE activity_change SET state=#{state} WHERE school_id=#{s} AND id=#{id}")
    void state(@Param("s") long s,@Param("id") long id,@Param("state") String state);
    @Select("SELECT * FROM activity_change WHERE school_id=#{s} AND post_id=#{id} AND state='pending'")
    List<Change> pending(@Param("s") long s,@Param("id") long id);
    @Select("SELECT * FROM activity_response WHERE school_id=#{s} AND change_id=#{id} AND state='pending'")
    List<Response> responses(@Param("s") long s,@Param("id") long id);
    @Select("SELECT id FROM activity_change WHERE school_id=#{s} AND state='pending' AND deadline<=#{now}")
    List<Long> due(@Param("s") long s,@Param("now") LocalDateTime now);
    @Insert("INSERT INTO workflow_notice(id,school_id,user_id,kind,ref_id,title,message,created_at,updated_at) VALUES(#{id},#{s},#{user},#{kind},#{ref},#{title},#{message},#{now},#{now}) ON DUPLICATE KEY UPDATE title=VALUES(title),message=VALUES(message),state='pending',updated_at=VALUES(updated_at)")
    void notice(@Param("id") long id,@Param("s") long s,@Param("user") long user,@Param("kind") String kind,@Param("ref") long ref,@Param("title") String title,@Param("message") String message,@Param("now") LocalDateTime now);
    @Update("UPDATE workflow_notice SET state='done',updated_at=#{now} WHERE school_id=#{s} AND kind=#{kind} AND ref_id=#{ref}")
    void finish(@Param("s") long s,@Param("kind") String kind,@Param("ref") long ref,@Param("now") LocalDateTime now);
    @Update("UPDATE workflow_notice SET state='done',updated_at=#{now} WHERE school_id=#{s} AND kind=#{kind} AND ref_id=#{ref} AND user_id=#{user}")
    void finishUser(@Param("s") long s,@Param("kind") String kind,@Param("ref") long ref,@Param("user") long user,@Param("now") LocalDateTime now);
    @Select("SELECT * FROM workflow_notice WHERE school_id=#{s} AND user_id=#{user} ORDER BY created_at DESC,id DESC LIMIT 100")
    List<Notice> notices(@Param("s") long s,@Param("user") long user);
    @Update("UPDATE workflow_notice SET state='read',updated_at=#{now} WHERE school_id=#{s} AND user_id=#{user} AND id=#{id} AND kind NOT IN ('change','transfer','invitation','leave_request')")
    void read(@Param("s") long s,@Param("user") long user,@Param("id") long id,@Param("now") LocalDateTime now);
    @Select("SELECT p.*,m.state FROM post p JOIN post_member m ON m.post_id=p.id AND m.school_id=p.school_id WHERE p.school_id=#{s} AND m.user_id=#{user} AND p.type IN ('buddy','reunion') ORDER BY p.activity_time DESC LIMIT 100")
    List<Participation> activities(@Param("s") long s,@Param("user") long user);
    @Insert("INSERT INTO workflow_audit(id,school_id,actor_id,kind,ref_id,reason,before_value,after_value,created_at) VALUES(#{id},#{s},#{actor},#{kind},#{ref},#{reason},#{before},#{after},#{now})")
    void audit(@Param("id") long id,@Param("s") long s,@Param("actor") long actor,@Param("kind") String kind,@Param("ref") long ref,@Param("reason") String reason,@Param("before") String before,@Param("after") String after,@Param("now") LocalDateTime now);
    @Select("SELECT * FROM workflow_audit WHERE school_id=#{s} ORDER BY created_at DESC,id DESC LIMIT 200")
    List<Audit> audits(@Param("s") long s);
}
