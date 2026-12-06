package com.unilink.server.mapper.buddy;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.unilink.server.entity.buddy.BuddyMatchingModels.CandidateAdminRow;
import com.unilink.server.entity.buddy.BuddyMatchingModels.CandidateGroup;
import com.unilink.server.entity.buddy.BuddyMatchingModels.CandidateMember;
import com.unilink.server.entity.buddy.BuddyMatchingModels.Intent;
import com.unilink.server.entity.buddy.BuddyModels.Post;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface BuddyMatchingMapper extends BaseMapper<Intent> {
    @Select("SELECT * FROM buddy_intent WHERE school_id=#{schoolId} AND id=#{id}")
    Intent intent(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("SELECT * FROM buddy_intent WHERE school_id=#{schoolId} AND id=#{id} FOR UPDATE")
    Intent lockIntent(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("SELECT * FROM buddy_intent WHERE school_id=#{schoolId} AND owner_id=#{ownerId} ORDER BY created_at DESC,id DESC")
    List<Intent> intents(@Param("schoolId") Long schoolId, @Param("ownerId") Long ownerId);

    @Select("SELECT * FROM buddy_intent WHERE school_id=#{schoolId} AND status='active' AND matching_deadline>#{now} ORDER BY created_at LIMIT #{limit}")
    List<Intent> activeIntents(@Param("schoolId") Long schoolId, @Param("now") LocalDateTime now,
            @Param("limit") int limit);

    @Select("SELECT * FROM post WHERE school_id=#{schoolId} AND type='buddy' AND hidden=FALSE "
            + "AND smart_recruitment=TRUE AND status IN ('recruiting','full') "
            + "AND joined_count<capacity AND activity_time>#{now} AND COALESCE(matching_deadline,activity_time)>#{now} "
            + "ORDER BY created_at LIMIT #{limit}")
    List<Post> activePosts(@Param("schoolId") Long schoolId, @Param("now") LocalDateTime now,
            @Param("limit") int limit);

    @Update("UPDATE buddy_intent SET activity_category=#{activityCategory},activity_project=#{activityProject},"
            + "time_windows=#{timeWindows},minimum_people=#{minimumPeople},maximum_people=#{maximumPeople},"
            + "matching_deadline=#{matchingDeadline},organizer_willingness=#{organizerWillingness},keywords=#{keywords},"
            + "version=version+1,updated_at=#{updatedAt} WHERE school_id=#{schoolId} AND id=#{id} AND owner_id=#{ownerId} AND status='active'")
    int updateIntent(Intent intent);

    /** 有效意向与已选组（尚未成局）的意向都可撤销；是否已成局由 service 先锁组判断。 */
    @Update("UPDATE buddy_intent SET status='cancelled',version=version+1,updated_at=#{now} "
            + "WHERE school_id=#{schoolId} AND id=#{id} AND owner_id=#{ownerId} AND status IN ('active','committed')")
    int cancelIntent(@Param("schoolId") Long schoolId, @Param("id") Long id,
            @Param("ownerId") Long ownerId, @Param("now") LocalDateTime now);

    @Insert("INSERT INTO buddy_candidate_group(id,school_id,activity_category,activity_project,suggested_start,suggested_end,"
            + "minimum_people,maximum_people,score,time_score,status,version,policy_name,active_signature,expires_at,created_at,updated_at) "
            + "VALUES(#{id},#{schoolId},#{activityCategory},#{activityProject},#{suggestedStart},#{suggestedEnd},"
            + "#{minimumPeople},#{maximumPeople},#{score},#{timeScore},#{status},#{version},#{policyName},#{activeSignature},#{expiresAt},#{createdAt},#{updatedAt}) "
            + "ON DUPLICATE KEY UPDATE id=id")
    int insertGroup(CandidateGroup group);

    @Insert("INSERT INTO buddy_candidate_entity(id,school_id,group_id,entity_type,entity_id,owner_id,created_at) "
            + "VALUES(#{id},#{schoolId},#{groupId},#{entityType},#{entityId},#{ownerId},#{now})")
    int insertGroupEntity(@Param("id") Long id, @Param("schoolId") Long schoolId,
            @Param("groupId") Long groupId, @Param("entityType") String entityType,
            @Param("entityId") Long entityId, @Param("ownerId") Long ownerId,
            @Param("now") LocalDateTime now);

    @Select("SELECT COUNT(*) FROM buddy_candidate_group g "
            + "JOIN buddy_candidate_entity a ON a.group_id=g.id AND a.school_id=g.school_id "
            + "JOIN buddy_candidate_entity b ON b.group_id=g.id AND b.school_id=g.school_id "
            + "WHERE g.school_id=#{schoolId} "
            + "AND a.entity_type=#{leftType} AND a.entity_id=#{leftId} "
            + "AND b.entity_type=#{rightType} AND b.entity_id=#{rightId}")
    int activePair(@Param("schoolId") Long schoolId, @Param("leftType") String leftType,
            @Param("leftId") Long leftId, @Param("rightType") String rightType,
            @Param("rightId") Long rightId);

    @Select("SELECT COUNT(*) FROM blocklist WHERE school_id=#{schoolId} AND "
            + "((blocker_id=#{leftUserId} AND blocked_id=#{rightUserId}) OR "
            + "(blocker_id=#{rightUserId} AND blocked_id=#{leftUserId}))")
    int blocked(@Param("schoolId") Long schoolId, @Param("leftUserId") Long leftUserId,
            @Param("rightUserId") Long rightUserId);

    @Select("SELECT COUNT(*) FROM buddy_candidate_entity a JOIN buddy_candidate_entity b "
            + "ON b.school_id=a.school_id AND b.group_id=a.group_id AND b.owner_id>a.owner_id "
            + "JOIN blocklist x ON x.school_id=a.school_id AND ((x.blocker_id=a.owner_id AND x.blocked_id=b.owner_id) "
            + "OR (x.blocker_id=b.owner_id AND x.blocked_id=a.owner_id)) "
            + "WHERE a.school_id=#{schoolId} AND a.group_id=#{groupId}")
    int groupBlockedPair(@Param("schoolId") Long schoolId, @Param("groupId") Long groupId);

    @Select("SELECT DISTINCT g.* FROM buddy_candidate_group g "
            + "JOIN buddy_candidate_entity e ON e.school_id=g.school_id AND e.group_id=g.id "
            + "WHERE g.school_id=#{schoolId} AND e.owner_id=#{userId} "
            + "AND g.status IN ('active','selected') AND g.expires_at>#{now} "
            + "ORDER BY g.status='selected' DESC,g.score DESC,g.created_at DESC")
    List<CandidateGroup> groupsForUser(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("now") LocalDateTime now);

    @Select("SELECT * FROM buddy_candidate_group WHERE school_id=#{schoolId} AND id=#{id}")
    CandidateGroup group(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("SELECT * FROM buddy_candidate_group WHERE school_id=#{schoolId} AND id=#{id} FOR UPDATE")
    CandidateGroup lockGroup(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("SELECT e.owner_id user_id,u.nickname,e.entity_type,e.entity_id,"
            + "CASE WHEN e.entity_type='POST' THEN p.title ELSE NULL END title,"
            + "COALESCE(i.activity_project,p.activity_project) activity_project,"
            + "COALESCE(i.keywords,p.match_keywords) keywords,c.decision "
            + "FROM buddy_candidate_entity e "
            + "JOIN unilink_user u ON u.school_id=e.school_id AND u.id=e.owner_id "
            + "LEFT JOIN buddy_intent i ON e.entity_type='INTENT' AND i.school_id=e.school_id AND i.id=e.entity_id "
            + "LEFT JOIN post p ON e.entity_type='POST' AND p.school_id=e.school_id AND p.id=e.entity_id "
            + "LEFT JOIN buddy_candidate_choice c ON c.school_id=e.school_id AND c.group_id=e.group_id AND c.user_id=e.owner_id "
            + "WHERE e.school_id=#{schoolId} AND e.group_id=#{groupId} ORDER BY e.created_at,e.id")
    List<CandidateMember> members(@Param("schoolId") Long schoolId, @Param("groupId") Long groupId);

    @Select("SELECT decision FROM buddy_candidate_choice WHERE school_id=#{schoolId} AND group_id=#{groupId} AND user_id=#{userId}")
    String decision(@Param("schoolId") Long schoolId, @Param("groupId") Long groupId,
            @Param("userId") Long userId);

    @Insert("INSERT INTO buddy_candidate_choice(id,school_id,group_id,user_id,decision,decided_at,created_at,updated_at) "
            + "VALUES(#{id},#{schoolId},#{groupId},#{userId},#{decision},#{decidedAt},#{now},#{now}) "
            + "ON DUPLICATE KEY UPDATE decision=VALUES(decision),decided_at=VALUES(decided_at),updated_at=VALUES(updated_at)")
    int choose(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("groupId") Long groupId,
            @Param("userId") Long userId, @Param("decision") String decision,
            @Param("decidedAt") LocalDateTime decidedAt, @Param("now") LocalDateTime now);

    @Insert("INSERT INTO buddy_candidate_choice(id,school_id,group_id,user_id,decision,created_at,updated_at) "
            + "VALUES(#{id},#{schoolId},#{groupId},#{userId},'shown',#{now},#{now}) "
            + "ON DUPLICATE KEY UPDATE updated_at=IF(decision='shown',VALUES(updated_at),updated_at)")
    int markShown(@Param("id") Long id, @Param("schoolId") Long schoolId,
            @Param("groupId") Long groupId, @Param("userId") Long userId,
            @Param("now") LocalDateTime now);

    @Select("SELECT COUNT(*) FROM buddy_candidate_entity WHERE school_id=#{schoolId} AND group_id=#{groupId} AND owner_id=#{userId}")
    int userInGroup(@Param("schoolId") Long schoolId, @Param("groupId") Long groupId,
            @Param("userId") Long userId);

    @Insert("INSERT IGNORE INTO buddy_match_commitment(id,school_id,user_id,group_id,created_at) "
            + "VALUES(#{id},#{schoolId},#{userId},#{groupId},#{now})")
    int commit(@Param("id") Long id, @Param("schoolId") Long schoolId,
            @Param("userId") Long userId, @Param("groupId") Long groupId,
            @Param("now") LocalDateTime now);

    @Delete("DELETE FROM buddy_match_commitment WHERE school_id=#{schoolId} AND user_id=#{userId} AND group_id=#{groupId} "
            + "AND NOT EXISTS (SELECT 1 FROM buddy_candidate_entity e WHERE e.school_id=#{schoolId} AND e.group_id=#{groupId} AND e.owner_id=#{userId})")
    int releaseCommitmentIfLeft(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("groupId") Long groupId);

    /** 只锁定该用户放进这个候选组的意向；同一用户其他项目的意向保持有效、继续匹配。返回值用于判断是否被别的组抢先锁定。 */
    @Update("UPDATE buddy_intent i JOIN buddy_candidate_entity e ON e.school_id=i.school_id AND e.entity_type='INTENT' AND e.entity_id=i.id "
            + "SET i.status='committed',i.committed_group_id=#{groupId},i.version=i.version+1,i.updated_at=#{now} "
            + "WHERE i.school_id=#{schoolId} AND i.owner_id=#{userId} AND i.status='active' AND e.group_id=#{groupId}")
    int commitGroupIntents(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("groupId") Long groupId, @Param("now") LocalDateTime now);

    @Update("UPDATE post p JOIN buddy_candidate_entity e ON e.school_id=p.school_id AND e.entity_type='POST' AND e.entity_id=p.id "
            + "SET p.smart_recruitment=FALSE,p.updated_at=#{now} "
            + "WHERE p.school_id=#{schoolId} AND p.author_id=#{userId} AND p.type='buddy' AND p.smart_recruitment=TRUE AND e.group_id=#{groupId}")
    int stopGroupPostRecruitment(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("groupId") Long groupId, @Param("now") LocalDateTime now);

    /** 把这个组里属于该用户的意向 / 帖子从其他候选组移除；该用户其他意向所在的候选组不受影响。 */
    @Delete("DELETE o FROM buddy_candidate_entity o JOIN buddy_candidate_entity e "
            + "ON e.school_id=o.school_id AND e.entity_type=o.entity_type AND e.entity_id=o.entity_id "
            + "WHERE e.school_id=#{schoolId} AND e.group_id=#{groupId} AND e.owner_id=#{userId} AND o.group_id!=#{groupId}")
    int removeGroupEntitiesFromOtherGroups(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("groupId") Long groupId);

    @Delete("DELETE FROM buddy_candidate_entity WHERE school_id=#{schoolId} AND entity_type=#{entityType} AND entity_id=#{entityId}")
    int removeEntityFromGroups(@Param("schoolId") Long schoolId, @Param("entityType") String entityType,
            @Param("entityId") Long entityId);

    @Update("UPDATE buddy_candidate_group g SET g.status='invalidated',g.active_signature=NULL,g.version=g.version+1,g.updated_at=#{now} "
            + "WHERE g.school_id=#{schoolId} AND g.status='active' AND (g.expires_at<=#{now} OR "
            + "(SELECT COUNT(DISTINCT e.owner_id) FROM buddy_candidate_entity e WHERE e.school_id=g.school_id AND e.group_id=g.id)<2)")
    int invalidateGroups(@Param("schoolId") Long schoolId, @Param("now") LocalDateTime now);

    @Update("UPDATE buddy_candidate_group SET status='invalidated',active_signature=NULL,version=version+1,updated_at=#{now} "
            + "WHERE school_id=#{schoolId} AND id=#{groupId} AND status='active'")
    int invalidateGroup(@Param("schoolId") Long schoolId, @Param("groupId") Long groupId,
            @Param("now") LocalDateTime now);

    @Update("UPDATE buddy_intent i JOIN buddy_match_commitment c ON c.school_id=i.school_id AND c.user_id=i.owner_id AND c.group_id=i.committed_group_id "
            + "JOIN buddy_candidate_group g ON g.school_id=c.school_id AND g.id=c.group_id "
            + "SET i.status='active',i.committed_group_id=NULL,i.version=i.version+1,i.updated_at=#{now} "
            + "WHERE i.school_id=#{schoolId} AND i.status='committed' AND i.matching_deadline>#{now} AND g.status='invalidated'")
    int reactivateInvalidatedIntents(@Param("schoolId") Long schoolId, @Param("now") LocalDateTime now);

    @Update("UPDATE post p JOIN buddy_match_commitment c ON c.school_id=p.school_id AND c.user_id=p.author_id "
            + "JOIN buddy_candidate_group g ON g.school_id=c.school_id AND g.id=c.group_id "
            + "JOIN buddy_candidate_entity e ON e.school_id=g.school_id AND e.group_id=g.id AND e.owner_id=c.user_id "
            + "AND e.entity_type='POST' AND e.entity_id=p.id "
            + "SET p.smart_recruitment=TRUE,p.updated_at=#{now} WHERE p.school_id=#{schoolId} AND p.type='buddy' "
            + "AND p.activity_time>#{now} AND COALESCE(p.matching_deadline,p.activity_time)>#{now} AND g.status='invalidated'")
    int reactivateInvalidatedPosts(@Param("schoolId") Long schoolId, @Param("now") LocalDateTime now);

    @Delete("DELETE c FROM buddy_match_commitment c JOIN buddy_candidate_group g ON g.school_id=c.school_id AND g.id=c.group_id "
            + "WHERE c.school_id=#{schoolId} AND g.status='invalidated'")
    int releaseInvalidatedCommitments(@Param("schoolId") Long schoolId);

    @Select("SELECT COUNT(DISTINCT owner_id) FROM buddy_candidate_entity WHERE school_id=#{schoolId} AND group_id=#{groupId}")
    int ownerCount(@Param("schoolId") Long schoolId, @Param("groupId") Long groupId);

    @Select("SELECT COUNT(*) FROM buddy_candidate_choice c WHERE c.school_id=#{schoolId} AND c.group_id=#{groupId} "
            + "AND c.decision='accepted' AND EXISTS(SELECT 1 FROM buddy_candidate_entity e WHERE e.school_id=c.school_id AND e.group_id=c.group_id AND e.owner_id=c.user_id)")
    int acceptedCount(@Param("schoolId") Long schoolId, @Param("groupId") Long groupId);

    @Update("UPDATE buddy_candidate_group SET status='selected',active_signature=NULL,version=version+1,formalized_at=#{now},updated_at=#{now} "
            + "WHERE school_id=#{schoolId} AND id=#{groupId} AND status='active'")
    int selectGroup(@Param("schoolId") Long schoolId, @Param("groupId") Long groupId,
            @Param("now") LocalDateTime now);

    @Insert("INSERT INTO buddy_policy_audit(id,school_id,action,group_id,policy_name,payload,created_at) "
            + "VALUES(#{id},#{schoolId},#{action},#{groupId},#{policyName},#{payload},#{now})")
    int audit(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("action") String action,
            @Param("groupId") Long groupId, @Param("policyName") String policyName,
            @Param("payload") String payload, @Param("now") LocalDateTime now);

    @Update("UPDATE buddy_intent SET status='expired',version=version+1,updated_at=#{now} "
            + "WHERE school_id=#{schoolId} AND status='active' AND matching_deadline<=#{now}")
    int expireIntents(@Param("schoolId") Long schoolId, @Param("now") LocalDateTime now);

    @Select("SELECT g.*,(SELECT COUNT(DISTINCT e.owner_id) FROM buddy_candidate_entity e WHERE e.school_id=g.school_id AND e.group_id=g.id) member_count,"
            + "(SELECT COUNT(*) FROM buddy_candidate_choice c WHERE c.school_id=g.school_id AND c.group_id=g.id AND c.decision='accepted') accepted_count "
            + "FROM buddy_candidate_group g WHERE g.school_id=#{schoolId} ORDER BY g.created_at DESC,g.id DESC LIMIT #{limit} OFFSET #{offset}")
    List<CandidateAdminRow> adminGroups(@Param("schoolId") Long schoolId, @Param("offset") int offset,
            @Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM buddy_candidate_group WHERE school_id=#{schoolId}")
    long adminGroupCount(@Param("schoolId") Long schoolId);
}
