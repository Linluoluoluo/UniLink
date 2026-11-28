package com.unilink.server.mapper.activity;
import com.unilink.server.entity.activity.AttendanceReport;
import org.apache.ibatis.annotations.*;
import java.time.LocalDateTime;
import java.util.List;
@Mapper public interface AttendanceMapper {
 @Insert("INSERT INTO attendance_report(id,school_id,post_id,target_id,reporter_id,kind,proposed_result,explanation,evidence_url,created_at,updated_at) VALUES(#{id},#{schoolId},#{postId},#{targetId},#{reporterId},#{kind},#{proposedResult},#{explanation},#{evidenceUrl},#{createdAt},#{updatedAt})") void insert(AttendanceReport r);
 String SELECT="SELECT r.*,p.title,u.nickname target_nickname FROM attendance_report r JOIN post p ON p.id=r.post_id AND p.school_id=r.school_id JOIN unilink_user u ON u.id=r.target_id AND u.school_id=r.school_id ";
 @Select(SELECT+"WHERE r.school_id=#{s} AND r.id=#{id}") AttendanceReport get(@Param("s")long s,@Param("id")long id);
 @Select(SELECT+"WHERE r.school_id=#{s} AND (r.target_id=#{user} OR r.reporter_id=#{user}) ORDER BY r.created_at DESC LIMIT 100") List<AttendanceReport> mine(@Param("s")long s,@Param("user")long user);
 @Select(SELECT+"WHERE r.school_id=#{s} ORDER BY r.created_at DESC LIMIT 200") List<AttendanceReport> admin(@Param("s")long s);
 @Select("SELECT COUNT(*) FROM attendance_report WHERE school_id=#{s} AND post_id=#{post} AND target_id=#{target} AND reporter_id=#{user} AND state IN ('pending','disputed')") int pending(@Param("s")long s,@Param("post")long post,@Param("target")long target,@Param("user")long user);
 @Update("UPDATE attendance_report SET reply=#{reply},state='disputed',updated_at=#{now} WHERE school_id=#{s} AND id=#{id}") void reply(@Param("s")long s,@Param("id")long id,@Param("reply")String reply,@Param("now")LocalDateTime now);
 @Update("UPDATE punctuality_record SET verification_state=#{state},updated_at=#{now} WHERE school_id=#{s} AND post_id=#{post} AND user_id=#{user}") void verification(@Param("s")long s,@Param("post")long post,@Param("user")long user,@Param("state")String state,@Param("now")LocalDateTime now);
 @Update("UPDATE attendance_report SET state='resolved',resolved_by=#{actor},resolution=#{result},reason=#{reason},updated_at=#{now} WHERE school_id=#{s} AND post_id=#{post} AND target_id=#{user} AND state IN ('pending','disputed')") void resolve(@Param("s")long s,@Param("post")long post,@Param("user")long user,@Param("actor")long actor,@Param("result")String result,@Param("reason")String reason,@Param("now")LocalDateTime now);
 @Select("SELECT id FROM attendance_report WHERE school_id=#{s} AND post_id=#{post} AND target_id=#{user} AND state IN ('pending','disputed')") List<Long> openIds(@Param("s")long s,@Param("post")long post,@Param("user")long user);
}
