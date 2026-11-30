package com.unilink.server.mapper.team;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.unilink.server.entity.team.TeamModels.*;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface TeamMapper extends BaseMapper<Team> {
    @Update("UPDATE team SET weekly_hours=#{hours},duration_weeks=#{weeks},recruit_deadline=#{deadline},updated_at=#{now} WHERE school_id=#{s} AND id=#{id}")
    void expectations(@Param("s") long s,@Param("id") long id,@Param("hours") Integer hours,@Param("weeks") Integer weeks,@Param("deadline") LocalDateTime deadline,@Param("now") LocalDateTime now);
    @Select("SELECT * FROM team_gap WHERE school_id=#{s} AND team_id=#{team} AND id=#{id}")
    Gap gap(@Param("s") long s,@Param("team") long team,@Param("id") Long id);
    @Update("UPDATE team_gap SET reserved=reserved+1,updated_at=#{now} WHERE school_id=#{s} AND id=#{id} AND filled+reserved<count")
    int reserve(@Param("s") long s,@Param("id") long id,@Param("now") LocalDateTime now);
    @Update("UPDATE team_gap SET reserved=reserved-1,filled=filled+#{filled},updated_at=#{now} WHERE school_id=#{s} AND id=#{id} AND reserved>0")
    int release(@Param("s") long s,@Param("id") long id,@Param("filled") int filled,@Param("now") LocalDateTime now);
    @Insert("INSERT INTO team_application(id,school_id,team_id,user_id,skill_tags,statement,gap_id,availability,portfolio_url,status,created_at,updated_at) VALUES(#{id},#{s},#{team},#{user},#{tags},#{statement},#{gap},#{availability},#{url},'pending',#{now},#{now}) ON DUPLICATE KEY UPDATE skill_tags=VALUES(skill_tags),statement=VALUES(statement),gap_id=VALUES(gap_id),availability=VALUES(availability),portfolio_url=VALUES(portfolio_url),status='pending',confirm_deadline=NULL,close_reason=NULL,updated_at=VALUES(updated_at)")
    void submitApplication(@Param("id") long id,@Param("s") long s,@Param("team") long team,@Param("user") long user,@Param("tags") String tags,@Param("statement") String statement,@Param("gap") Long gap,@Param("availability") String availability,@Param("url") String url,@Param("now") LocalDateTime now);
    @Update("UPDATE team_application SET status='invited',confirm_deadline=#{deadline},decided_by=#{owner},updated_at=#{now} WHERE school_id=#{s} AND team_id=#{team} AND user_id=#{user} AND status='pending'")
    void invite(@Param("s") long s,@Param("team") long team,@Param("user") long user,@Param("deadline") LocalDateTime deadline,@Param("owner") long owner,@Param("now") LocalDateTime now);
    @Select("SELECT a.*,u.nickname FROM team_application a JOIN unilink_user u ON u.id=a.user_id AND u.school_id=a.school_id WHERE a.school_id=#{s} AND a.id=#{id}")
    Application applicationById(@Param("s") long s,@Param("id") long id);
    @Select("SELECT a.*,u.nickname FROM team_application a JOIN unilink_user u ON u.id=a.user_id AND u.school_id=a.school_id WHERE a.school_id=#{s} ORDER BY a.created_at DESC LIMIT 100")
    List<Application> allApplications(@Param("s") long s);
    @Select("SELECT * FROM team_application WHERE school_id=#{s} AND status='invited' AND confirm_deadline<=#{now}")
    List<Application> dueInvitations(@Param("s") long s,@Param("now") LocalDateTime now);
    @Select("SELECT * FROM team_application WHERE school_id=#{s} AND team_id=#{team} AND status IN ('pending','invited')")
    List<Application> openApplications(@Param("s") long s,@Param("team") long team);
    @Update("UPDATE team_application SET status=#{state},close_reason=#{reason},updated_at=#{now} WHERE school_id=#{s} AND id=#{id}")
    void applicationState(@Param("s") long s,@Param("id") long id,@Param("state") String state,@Param("reason") String reason,@Param("now") LocalDateTime now);
    @Update("UPDATE team_member SET gap_id=#{gap},updated_at=#{now} WHERE school_id=#{s} AND team_id=#{team} AND user_id=#{user}")
    void switchRole(@Param("s") long s,@Param("team") long team,@Param("user") long user,@Param("gap") long gap,@Param("now") LocalDateTime now);
    @Update("UPDATE team SET status='cancelled',updated_at=#{now} WHERE school_id=#{s} AND id=#{id}")
    void cancel(@Param("s") long s,@Param("id") long id,@Param("now") LocalDateTime now);

    String TEAM_SELECT = """
            SELECT t.id, t.school_id, t.owner_id, t.competition_id, c.name competition_name, c.category competition_category,
                   t.name, t.intro, t.weekly_hours,t.duration_weeks,t.recruit_deadline,t.status, t.hidden, t.moderation_reason, t.created_at,
                   (SELECT COUNT(*) FROM team_member m WHERE m.school_id=t.school_id AND m.team_id=t.id) member_count,
                   (SELECT COALESCE(SUM(g.count-g.filled-g.reserved),0) FROM team_gap g WHERE g.school_id=t.school_id AND g.team_id=t.id) open_slots
            FROM team t JOIN competition c ON c.id=t.competition_id AND c.school_id=t.school_id
            """;
    String TEAM_FILTER = """
            WHERE t.school_id=#{schoolId}
            <if test="competitionId != null">AND t.competition_id=#{competitionId}</if>
            <if test="category != null">AND c.category=#{category}</if>
            <if test="mode != 'admin'">AND t.hidden=FALSE</if>
            <if test="mode == 'recruiting'">AND t.status='recruiting' AND (t.recruit_deadline IS NULL OR t.recruit_deadline>DATE_ADD(UTC_TIMESTAMP(),INTERVAL 8 HOUR))</if>
            <if test="mode == 'mine'">AND t.owner_id=#{userId}</if>
            <if test="mode == 'joined'">AND EXISTS (SELECT 1 FROM team_member m2 WHERE m2.school_id=t.school_id AND m2.team_id=t.id AND m2.user_id=#{userId})</if>
            """;

    @Select("<script>" + TEAM_SELECT + TEAM_FILTER + " ORDER BY t.created_at DESC, t.id DESC LIMIT #{limit} OFFSET #{offset}</script>")
    List<TeamRow> teams(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("mode") String mode, @Param("competitionId") Long competitionId,
            @Param("category") String category, @Param("offset") int offset, @Param("limit") int limit);

    @Select("<script>SELECT COUNT(*) FROM team t JOIN competition c ON c.id=t.competition_id AND c.school_id=t.school_id "
            + TEAM_FILTER + "</script>")
    long teamCount(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("mode") String mode, @Param("competitionId") Long competitionId,
            @Param("category") String category);

    @Select(TEAM_SELECT + " WHERE t.school_id=#{schoolId} AND t.id=#{id}")
    TeamRow team(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select(TEAM_SELECT + " WHERE t.school_id=#{schoolId} AND t.id=#{id} FOR UPDATE")
    TeamRow lockTeam(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("SELECT identity FROM unilink_user WHERE school_id=#{schoolId} AND id=#{id}")
    String identityOf(@Param("schoolId") Long schoolId, @Param("id") Long id);

    // ---- 技能标签 ----

    @Select("SELECT id,school_id,name,preset FROM skill_tag WHERE school_id=#{schoolId} ORDER BY preset DESC,name")
    List<SkillTag> skillTags(@Param("schoolId") Long schoolId);

    @Select("SELECT id,school_id,name,preset FROM skill_tag WHERE school_id=#{schoolId} AND name=#{name}")
    SkillTag skillTagByName(@Param("schoolId") Long schoolId, @Param("name") String name);

    @Select("SELECT id,school_id,name,preset FROM skill_tag WHERE school_id=#{schoolId} AND id=#{id}")
    SkillTag skillTag(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Insert("INSERT INTO skill_tag(id,school_id,name,preset,created_at,updated_at) VALUES(#{t.id},#{t.schoolId},#{t.name},#{t.preset},#{now},#{now})")
    int insertSkillTag(@Param("t") SkillTag tag, @Param("now") LocalDateTime now);

    // ---- 个人资料 ----

    @Select("SELECT user_id,school_id,skill_tags,weekly_hours,target_event,created_at,updated_at FROM team_profile WHERE school_id=#{schoolId} AND user_id=#{userId}")
    Profile profile(@Param("schoolId") Long schoolId, @Param("userId") Long userId);

    @Insert("INSERT INTO team_profile(user_id,school_id,skill_tags,weekly_hours,target_event,created_at,updated_at) "
            + "VALUES(#{p.userId},#{p.schoolId},#{p.skillTags},#{p.weeklyHours},#{p.targetEvent},#{now},#{now})")
    int insertProfile(@Param("p") Profile profile, @Param("now") LocalDateTime now);

    @Update("UPDATE team_profile SET skill_tags=#{p.skillTags},weekly_hours=#{p.weeklyHours},target_event=#{p.targetEvent},updated_at=#{now} "
            + "WHERE user_id=#{p.userId} AND school_id=#{p.schoolId}")
    int updateProfile(@Param("p") Profile profile, @Param("now") LocalDateTime now);

    // ---- 赛事 ----

    @Select("SELECT id,school_id,name,custom,category FROM competition WHERE school_id=#{schoolId} ORDER BY custom,id")
    List<Competition> competitions(@Param("schoolId") Long schoolId);

    @Select("SELECT id,school_id,name,custom,category FROM competition WHERE school_id=#{schoolId} AND id=#{id}")
    Competition competition(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Insert("INSERT INTO competition(id,school_id,name,custom,category,created_at,updated_at) VALUES(#{c.id},#{c.schoolId},#{c.name},#{c.custom},#{c.category},#{now},#{now})")
    int insertCompetition(@Param("c") Competition competition, @Param("now") LocalDateTime now);

    // ---- 队伍 / 成员 / 缺口 ----

    @Insert("""
            INSERT INTO team(id,school_id,owner_id,competition_id,name,intro,status,hidden,created_at,updated_at)
            VALUES(#{id},#{schoolId},#{ownerId},#{competitionId},#{name},#{intro},'recruiting',FALSE,#{now},#{now})
            """)
    int insertTeam(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("ownerId") Long ownerId,
            @Param("competitionId") Long competitionId, @Param("name") String name,
            @Param("intro") String intro, @Param("now") LocalDateTime now);

    @Insert("INSERT INTO team_member(id,school_id,team_id,user_id,owner,gap_id,created_at,updated_at) "
            + "VALUES(#{id},#{schoolId},#{teamId},#{userId},#{owner},#{gapId},#{now},#{now})")
    int insertMember(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("teamId") Long teamId,
            @Param("userId") Long userId, @Param("owner") boolean owner, @Param("gapId") Long gapId,
            @Param("now") LocalDateTime now);

    @Delete("DELETE FROM team_member WHERE school_id=#{schoolId} AND team_id=#{teamId} AND user_id=#{userId}")
    int removeMember(@Param("schoolId") Long schoolId, @Param("teamId") Long teamId, @Param("userId") Long userId);

    @Select("""
            SELECT m.id,m.school_id,m.team_id,m.user_id,m.owner,m.gap_id,u.nickname FROM team_member m
            JOIN unilink_user u ON u.id=m.user_id AND u.school_id=m.school_id
            WHERE m.school_id=#{schoolId} AND m.team_id=#{teamId} ORDER BY m.owner DESC,m.created_at,m.id
            """)
    List<Member> members(@Param("schoolId") Long schoolId, @Param("teamId") Long teamId);

    @Select("""
            SELECT m.id,m.school_id,m.team_id,m.user_id,m.owner,m.gap_id,u.nickname FROM team_member m
            JOIN unilink_user u ON u.id=m.user_id AND u.school_id=m.school_id
            WHERE m.school_id=#{schoolId} AND m.team_id=#{teamId} AND m.user_id=#{userId}
            """)
    Member member(@Param("schoolId") Long schoolId, @Param("teamId") Long teamId, @Param("userId") Long userId);

    @Select("SELECT COUNT(*) FROM team_member WHERE school_id=#{schoolId} AND team_id=#{teamId} AND user_id=#{userId}")
    long memberExists(@Param("schoolId") Long schoolId, @Param("teamId") Long teamId, @Param("userId") Long userId);

    @Insert("INSERT INTO team_gap(id,school_id,team_id,skill_tag_id,count,filled,note,created_at,updated_at) "
            + "VALUES(#{id},#{schoolId},#{teamId},#{skillTagId},#{count},0,#{note},#{now},#{now})")
    int insertGap(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("teamId") Long teamId,
            @Param("skillTagId") Long skillTagId, @Param("count") int count,
            @Param("note") String note, @Param("now") LocalDateTime now);

    @Select("""
            SELECT g.id,g.school_id,g.team_id,g.skill_tag_id,s.name tag_name,g.count,g.filled,g.reserved,g.note
            FROM team_gap g JOIN skill_tag s ON s.id=g.skill_tag_id AND s.school_id=g.school_id
            WHERE g.school_id=#{schoolId} AND g.team_id=#{teamId} ORDER BY g.created_at,g.id
            """)
    List<Gap> gaps(@Param("schoolId") Long schoolId, @Param("teamId") Long teamId);

    /** 锁定下一个未补满的缺口（优先匹配申请技能），FOR UPDATE 保证并发补位不超发。 */
    @Select("""
            <script>
            SELECT g.id,g.school_id,g.team_id,g.skill_tag_id,s.name tag_name,g.count,g.filled,g.reserved,g.note
            FROM team_gap g JOIN skill_tag s ON s.id=g.skill_tag_id AND s.school_id=g.school_id
            WHERE g.school_id=#{schoolId} AND g.team_id=#{teamId} AND g.filled+g.reserved &lt; g.count
            <if test="tagIds != null and tagIds.size() &gt; 0">
                AND g.skill_tag_id IN <foreach collection="tagIds" item="tagId" open="(" separator="," close=")">#{tagId}</foreach>
            </if>
            ORDER BY g.created_at, g.id LIMIT 1 FOR UPDATE
            </script>
            """)
    Gap lockNextGap(@Param("schoolId") Long schoolId, @Param("teamId") Long teamId,
            @Param("tagIds") List<Long> tagIds);

    /** 补一格缺口；注解未用 script 包裹，比较符必须写真实字符，写成 XML 实体会被 MySQL 当成列名。 */
    @Update("UPDATE team_gap SET filled=filled+1,updated_at=#{now} WHERE school_id=#{schoolId} AND id=#{gapId} AND filled < count")
    int fillGap(@Param("schoolId") Long schoolId, @Param("gapId") Long gapId, @Param("now") LocalDateTime now);

    /** 回补一格缺口（成员退出）；下界用 >= 兜底，避免 filled 被减成负数。 */
    @Update("UPDATE team_gap SET filled=filled-1,updated_at=#{now} WHERE school_id=#{schoolId} AND id=#{gapId} AND filled >= 1")
    int unfillGap(@Param("schoolId") Long schoolId, @Param("gapId") Long gapId, @Param("now") LocalDateTime now);

    @Select("SELECT COALESCE(SUM(count-filled-reserved),0) FROM team_gap WHERE school_id=#{schoolId} AND team_id=#{teamId}")
    int openSlots(@Param("schoolId") Long schoolId, @Param("teamId") Long teamId);

    @Update("UPDATE team SET status='closed',updated_at=#{now} WHERE school_id=#{schoolId} AND id=#{id} AND status='recruiting'")
    int closeTeam(@Param("schoolId") Long schoolId, @Param("id") Long id, @Param("now") LocalDateTime now);

    @Update("UPDATE team SET status='recruiting',updated_at=#{now} WHERE school_id=#{schoolId} AND id=#{id} AND status='closed'")
    int reopenTeam(@Param("schoolId") Long schoolId, @Param("id") Long id, @Param("now") LocalDateTime now);

    @Update("UPDATE team SET hidden=#{hidden},moderation_reason=#{reason},updated_at=#{now} WHERE school_id=#{schoolId} AND id=#{id}")
    int moderate(@Param("schoolId") Long schoolId, @Param("id") Long id, @Param("hidden") boolean hidden,
            @Param("reason") String reason, @Param("now") LocalDateTime now);

    // ---- 申请 ----

    @Insert("""
            INSERT INTO team_application(id,school_id,team_id,user_id,skill_tags,statement,status,created_at,updated_at)
            VALUES(#{id},#{schoolId},#{teamId},#{userId},#{skillTags},#{statement},'pending',#{now},#{now})
            """)
    int insertApplication(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("teamId") Long teamId,
            @Param("userId") Long userId, @Param("skillTags") String skillTags,
            @Param("statement") String statement, @Param("now") LocalDateTime now);

    @Select("""
            SELECT a.id,a.school_id,a.team_id,a.user_id,u.nickname,a.skill_tags,a.statement,a.status,a.decided_by,a.gap_id,a.availability,a.portfolio_url,a.confirm_deadline,a.close_reason,a.created_at
            FROM team_application a JOIN unilink_user u ON u.id=a.user_id AND u.school_id=a.school_id
            WHERE a.school_id=#{schoolId} AND a.team_id=#{teamId} AND (a.status=#{status} OR a.status='invited')
            ORDER BY a.created_at,a.id
            """)
    List<Application> applications(@Param("schoolId") Long schoolId, @Param("teamId") Long teamId,
            @Param("status") String status);

    @Select("""
            SELECT a.id,a.school_id,a.team_id,a.user_id,u.nickname,a.skill_tags,a.statement,a.status,a.decided_by,a.gap_id,a.availability,a.portfolio_url,a.confirm_deadline,a.close_reason,a.created_at
            FROM team_application a JOIN unilink_user u ON u.id=a.user_id AND u.school_id=a.school_id
            WHERE a.school_id=#{schoolId} AND a.user_id=#{userId} ORDER BY a.created_at DESC,a.id DESC LIMIT 50
            """)
    List<Application> applicationsForUser(@Param("schoolId") Long schoolId, @Param("userId") Long userId);

    @Select("""
            SELECT a.id,a.school_id,a.team_id,a.user_id,u.nickname,a.skill_tags,a.statement,a.status,a.decided_by,a.gap_id,a.availability,a.portfolio_url,a.confirm_deadline,a.close_reason,a.created_at
            FROM team_application a JOIN unilink_user u ON u.id=a.user_id AND u.school_id=a.school_id
            WHERE a.school_id=#{schoolId} AND a.team_id=#{teamId} AND a.user_id=#{userId}
            """)
    Application application(@Param("schoolId") Long schoolId, @Param("teamId") Long teamId,
            @Param("userId") Long userId);

    @Update("""
            UPDATE team_application SET status=#{status},decided_by=#{decidedBy},updated_at=#{now}
            WHERE school_id=#{schoolId} AND team_id=#{teamId} AND user_id=#{userId} AND status='pending'
            """)
    int decideApplication(@Param("schoolId") Long schoolId, @Param("teamId") Long teamId,
            @Param("userId") Long userId, @Param("status") String status,
            @Param("decidedBy") Long decidedBy, @Param("now") LocalDateTime now);

    // ---- 反向匹配：「这 N 个队缺你」 ----

    String MATCHING_ELIGIBILITY = """
            AND t.owner_id != #{userId}
            AND (t.recruit_deadline IS NULL OR t.recruit_deadline > UTC_TIMESTAMP() + INTERVAL 8 HOUR)
            AND NOT EXISTS (SELECT 1 FROM team_member m WHERE m.school_id=t.school_id
                AND m.team_id=t.id AND m.user_id=#{userId})
            AND NOT EXISTS (SELECT 1 FROM team_application a WHERE a.school_id=t.school_id
                AND a.team_id=t.id AND a.user_id=#{userId} AND a.status IN ('pending','invited'))
            AND NOT EXISTS (SELECT 1 FROM blocklist b WHERE b.school_id=t.school_id
                AND ((b.blocker_id=#{userId} AND b.blocked_id=t.owner_id)
                    OR (b.blocker_id=t.owner_id AND b.blocked_id=#{userId})))
            """;

    @Select("""
            <script>
            WITH eligible_teams AS (
                SELECT t.id,t.owner_id,t.name,t.school_id,c.name AS competition_name,c.category AS category,
                       t.weekly_hours,t.duration_weeks,t.created_at,t.recruit_deadline
                FROM team t
                JOIN competition c ON c.school_id=t.school_id AND c.id=t.competition_id
                WHERE t.school_id=#{schoolId} AND t.status='recruiting' AND t.hidden=FALSE
                <if test="category != null">AND c.category=#{category}</if>
            """ + MATCHING_ELIGIBILITY + """
                AND EXISTS (SELECT 1 FROM team_gap g WHERE g.school_id=t.school_id
                    AND g.team_id=t.id AND g.filled+g.reserved &lt; g.count)
                ORDER BY (c.name = #{event}) DESC,t.created_at DESC,t.id DESC LIMIT 128
            )
            SELECT t.id team_id,t.owner_id,t.name team_name,t.competition_name,t.category,t.weekly_hours,t.duration_weeks,
                   t.created_at,t.recruit_deadline,g.id gap_id,s.name tag_name,g.count seats,g.filled,g.reserved
            FROM eligible_teams t
            JOIN team_gap g ON g.school_id=t.school_id AND g.team_id=t.id AND g.filled+g.reserved &lt; g.count
            JOIN skill_tag s ON s.school_id=t.school_id AND s.id=g.skill_tag_id
            ORDER BY (t.competition_name = #{event}) DESC,t.created_at DESC,t.id DESC,g.id
            </script>
            """)
    List<RecruitmentSlot> matchingRecruitmentSlots(@Param("schoolId") long schoolId,
            @Param("userId") long userId, @Param("event") String event,
            @Param("category") String category);

    @Select("""
            <script>
            SELECT t.id team_id, t.name team_name, c.name competition_name, c.category,
                   (SELECT COUNT(*) FROM team_gap g2 JOIN skill_tag s3 ON s3.id=g2.skill_tag_id AND s3.school_id=g2.school_id
                     WHERE g2.school_id=t.school_id AND g2.team_id=t.id AND g2.filled+g2.reserved &lt; g2.count
                       AND JSON_CONTAINS(p.skill_tags, JSON_QUOTE(s3.name))) matches,
                   (SELECT GROUP_CONCAT(s4.name) FROM team_gap g3 JOIN skill_tag s4 ON s4.id=g3.skill_tag_id AND s4.school_id=g3.school_id
                     WHERE g3.school_id=t.school_id AND g3.team_id=t.id AND g3.filled+g3.reserved &lt; g3.count) missing_tags
            FROM team t
            JOIN competition c ON c.id=t.competition_id AND c.school_id=t.school_id
            JOIN team_profile p ON p.school_id=t.school_id AND p.user_id=#{userId}
            WHERE t.school_id=#{schoolId} AND t.status='recruiting' AND t.hidden=FALSE
              <if test="category != null">AND c.category=#{category}</if>
            """ + MATCHING_ELIGIBILITY + """
              AND EXISTS (SELECT 1 FROM team_gap g JOIN skill_tag s ON s.id=g.skill_tag_id AND s.school_id=g.school_id
                          WHERE g.school_id=t.school_id AND g.team_id=t.id AND g.filled+g.reserved &lt; g.count
                            AND JSON_CONTAINS(p.skill_tags, JSON_QUOTE(s.name)))
            ORDER BY (c.name = p.target_event) DESC, matches DESC, t.created_at DESC LIMIT #{limit}
            </script>
            """)
    List<Candidate> matchingTeams(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("category") String category, @Param("limit") int limit);
}
