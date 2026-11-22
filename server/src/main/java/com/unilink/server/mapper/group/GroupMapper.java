package com.unilink.server.mapper.group;

import com.unilink.server.entity.group.GroupModels.AdminGroupRow;
import com.unilink.server.entity.group.GroupModels.BuddyPost;
import com.unilink.server.entity.group.GroupModels.GroupItemRow;
import com.unilink.server.entity.group.GroupModels.GroupRow;
import com.unilink.server.entity.group.GroupModels.MemberRow;
import com.unilink.server.entity.group.GroupModels.MessageRow;
import com.unilink.server.entity.group.GroupModels.Peer;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface GroupMapper {
    @Select("SELECT * FROM chat_group WHERE school_id=#{s} AND source_team_id=#{team} AND status!='disbanded'")
    GroupRow byTeam(@Param("s")long s,@Param("team")long team);
    @Update("UPDATE chat_group SET source_team_id=#{team} WHERE school_id=#{s} AND id=#{id}")
    void sourceTeam(@Param("s")long s,@Param("id")long id,@Param("team")long team);


    @Select("""
            SELECT id, school_id, nickname, auth_status
            FROM unilink_user WHERE school_id=#{schoolId} AND id=#{id}
            """)
    Peer peer(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("""
            SELECT id, title, hidden FROM post
            WHERE school_id=#{schoolId} AND id=#{id} AND type IN ('buddy','reunion')
            """)
    BuddyPost buddy(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("""
            SELECT user_id FROM post_member
            WHERE school_id=#{schoolId} AND post_id=#{postId} AND state='joined'
            ORDER BY created_at, id
            """)
    List<Long> buddyMembers(@Param("schoolId") Long schoolId, @Param("postId") Long postId);

    @Select("""
            SELECT id, school_id, name, owner_id, source_post_id, member_limit, last_active_at, status
            FROM chat_group
            WHERE school_id=#{schoolId} AND source_post_id=#{postId} AND status<>'disbanded'
            ORDER BY id DESC LIMIT 1
            """)
    GroupRow groupByPost(@Param("schoolId") Long schoolId, @Param("postId") Long postId);

    @Select("""
            SELECT id, school_id, name, owner_id, source_post_id, member_limit, last_active_at, status
            FROM chat_group WHERE school_id=#{schoolId} AND id=#{id} FOR UPDATE
            """)
    GroupRow lock(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("""
            SELECT id, school_id, name, owner_id, source_post_id, member_limit, last_active_at, status
            FROM chat_group WHERE school_id=#{schoolId} AND id=#{id}
            """)
    GroupRow find(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Insert("""
            INSERT INTO chat_group(id, school_id, name, owner_id, source_post_id, member_limit, last_active_at, status, created_at, updated_at)
            VALUES(#{id}, #{schoolId}, #{name}, #{ownerId}, #{sourcePostId}, 50, #{now}, 'active', #{now}, #{now})
            """)
    int insertGroup(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("name") String name,
            @Param("ownerId") Long ownerId, @Param("sourcePostId") Long sourcePostId, @Param("now") LocalDateTime now);

    @Insert("""
            INSERT INTO chat_group_member(id, school_id, group_id, user_id, created_at)
            VALUES(#{id}, #{schoolId}, #{groupId}, #{userId}, #{now})
            """)
    int insertMember(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("groupId") Long groupId,
            @Param("userId") Long userId, @Param("now") LocalDateTime now);

    @Delete("""
            DELETE FROM chat_group_member
            WHERE school_id=#{schoolId} AND group_id=#{groupId} AND user_id=#{userId}
            """)
    int deleteMember(@Param("schoolId") Long schoolId, @Param("groupId") Long groupId, @Param("userId") Long userId);

    @Select("""
            SELECT COUNT(*) FROM chat_group_member
            WHERE school_id=#{schoolId} AND group_id=#{groupId} AND user_id=#{userId}
            """)
    long membership(@Param("schoolId") Long schoolId, @Param("groupId") Long groupId, @Param("userId") Long userId);

    @Select("SELECT COUNT(*) FROM chat_group_member WHERE school_id=#{schoolId} AND group_id=#{groupId}")
    int memberCount(@Param("schoolId") Long schoolId, @Param("groupId") Long groupId);

    @Select("""
            SELECT user_id FROM chat_group_member
            WHERE school_id=#{schoolId} AND group_id=#{groupId}
            """)
    List<Long> memberIds(@Param("schoolId") Long schoolId, @Param("groupId") Long groupId);

    @Select("""
            SELECT m.user_id, u.nickname
            FROM chat_group_member m
            JOIN unilink_user u ON u.school_id=m.school_id AND u.id=m.user_id
            WHERE m.school_id=#{schoolId} AND m.group_id=#{groupId}
            ORDER BY m.created_at, m.id
            """)
    List<MemberRow> members(@Param("schoolId") Long schoolId, @Param("groupId") Long groupId);

    @Update("""
            UPDATE chat_group
            SET status=#{status}, last_active_at=#{activeAt}, updated_at=#{now}
            WHERE school_id=#{schoolId} AND id=#{id}
            """)
    int touch(@Param("schoolId") Long schoolId, @Param("id") Long id, @Param("status") String status,
            @Param("activeAt") LocalDateTime activeAt, @Param("now") LocalDateTime now);

    @Update("""
            UPDATE chat_group SET status='disbanded', updated_at=#{now}
            WHERE school_id=#{schoolId} AND id=#{id}
            """)
    int disband(@Param("schoolId") Long schoolId, @Param("id") Long id, @Param("now") LocalDateTime now);

    @Update("""
            UPDATE chat_group SET status='dormant', updated_at=#{now}
            WHERE school_id=#{schoolId} AND status='active' AND last_active_at <= #{deadline}
            """)
    int dormant(@Param("schoolId") Long schoolId, @Param("deadline") LocalDateTime deadline,
            @Param("now") LocalDateTime now);

    @Select("""
            SELECT g.id, g.name, g.owner_id, g.member_limit, g.status, g.last_active_at,
                   (SELECT COUNT(*) FROM chat_group_member m
                     WHERE m.school_id=g.school_id AND m.group_id=g.id) AS member_count,
                   (SELECT msg.content FROM chat_message msg
                     WHERE msg.school_id=g.school_id AND msg.group_id=g.id
                     ORDER BY msg.id DESC LIMIT 1) AS last_content
            FROM chat_group g
            JOIN chat_group_member me ON me.school_id=g.school_id AND me.group_id=g.id AND me.user_id=#{userId}
            WHERE g.school_id=#{schoolId} AND g.status=#{status}
            ORDER BY g.last_active_at DESC, g.id DESC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<GroupItemRow> groups(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("status") String status, @Param("offset") int offset, @Param("limit") int limit);

    @Select("""
            SELECT COUNT(*) FROM chat_group g
            JOIN chat_group_member me ON me.school_id=g.school_id AND me.group_id=g.id AND me.user_id=#{userId}
            WHERE g.school_id=#{schoolId} AND g.status=#{status}
            """)
    long groupCount(@Param("schoolId") Long schoolId, @Param("userId") Long userId, @Param("status") String status);

    @Insert("""
            INSERT INTO chat_message(id, school_id, conversation_id, group_id, sender_id, content, created_at)
            VALUES(#{id}, #{schoolId}, NULL, #{groupId}, #{senderId}, #{content}, #{now})
            """)
    int insertMessage(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("groupId") Long groupId,
            @Param("senderId") Long senderId, @Param("content") String content, @Param("now") LocalDateTime now);

    @Select("""
            <script>
            SELECT m.id, m.group_id, m.sender_id, m.content, m.created_at, u.nickname AS sender_nickname
            FROM chat_message m
            JOIN unilink_user u ON u.id=m.sender_id AND u.school_id=m.school_id
            WHERE m.school_id=#{schoolId} AND m.group_id=#{groupId}
            <if test="beforeId != null">AND m.id &lt; #{beforeId}</if>
            <if test="afterId != null">AND m.id &gt; #{afterId}</if>
            ORDER BY m.id
            <choose>
              <when test="afterId != null">ASC</when>
              <otherwise>DESC</otherwise>
            </choose>
            LIMIT #{limit}
            </script>
            """)
    List<MessageRow> messages(@Param("schoolId") Long schoolId, @Param("groupId") Long groupId,
            @Param("beforeId") Long beforeId, @Param("afterId") Long afterId, @Param("limit") int limit);

    @Select("""
            SELECT g.id, g.name, u.nickname AS owner_nickname, g.status, g.last_active_at, p.title AS source_title,
                   (SELECT COUNT(*) FROM chat_group_member m
                     WHERE m.school_id=g.school_id AND m.group_id=g.id) AS member_count
            FROM chat_group g
            JOIN unilink_user u ON u.school_id=g.school_id AND u.id=g.owner_id
            LEFT JOIN post p ON p.school_id=g.school_id AND p.id=g.source_post_id
            WHERE g.school_id=#{schoolId}
            ORDER BY g.last_active_at DESC, g.id DESC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<AdminGroupRow> adminGroups(@Param("schoolId") Long schoolId, @Param("offset") int offset,
            @Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM chat_group WHERE school_id=#{schoolId}")
    long adminGroupCount(@Param("schoolId") Long schoolId);
}
