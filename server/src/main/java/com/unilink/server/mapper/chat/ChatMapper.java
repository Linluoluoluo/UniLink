package com.unilink.server.mapper.chat;

import com.unilink.server.entity.chat.ChatModels.AdminBlockRow;
import com.unilink.server.entity.chat.ChatModels.AdminConversationRow;
import com.unilink.server.entity.chat.ChatModels.AdminFriendRow;
import com.unilink.server.entity.chat.ChatModels.BlockItemRow;
import com.unilink.server.entity.chat.ChatModels.BlockRow;
import com.unilink.server.entity.chat.ChatModels.ConversationListRow;
import com.unilink.server.entity.chat.ChatModels.ConversationRow;
import com.unilink.server.entity.chat.ChatModels.FriendItemRow;
import com.unilink.server.entity.chat.ChatModels.FriendRequestRow;
import com.unilink.server.entity.chat.ChatModels.FriendshipRow;
import com.unilink.server.entity.chat.ChatModels.IceRow;
import com.unilink.server.entity.chat.ChatModels.MessageRow;
import com.unilink.server.entity.chat.ChatModels.Peer;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ChatMapper {

    String PEER_COLUMNS = "id, school_id, nickname, college, academy, major, auth_status, role";

    @Select("SELECT " + PEER_COLUMNS + " FROM unilink_user WHERE id=#{id}")
    Peer userById(@Param("id") Long id);

    @Select("SELECT " + PEER_COLUMNS + " FROM unilink_user WHERE school_id=#{schoolId} AND id=#{id}")
    Peer peer(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("""
            SELECT id, school_id, nickname, college, academy, major, auth_status, role
            FROM unilink_user
            WHERE school_id=#{schoolId} AND auth_status='approved' AND id<>#{selfId}
              AND nickname LIKE CONCAT('%', #{keyword}, '%')
            ORDER BY id LIMIT #{limit}
            """)
    List<Peer> search(@Param("schoolId") Long schoolId, @Param("selfId") Long selfId,
            @Param("keyword") String keyword, @Param("limit") int limit);

    @Select("""
            SELECT id, school_id, from_user_id, to_user_id, status, created_at
            FROM friend_request
            WHERE school_id=#{schoolId} AND from_user_id=#{fromUserId} AND to_user_id=#{toUserId} AND status='pending'
            ORDER BY id DESC LIMIT 1
            """)
    FriendRequestRow pending(@Param("schoolId") Long schoolId, @Param("fromUserId") Long fromUserId,
            @Param("toUserId") Long toUserId);

    @Insert("""
            INSERT INTO friend_request(id, school_id, from_user_id, to_user_id, status, created_at, updated_at)
            VALUES(#{id}, #{schoolId}, #{fromUserId}, #{toUserId}, 'pending', #{now}, #{now})
            """)
    int insertRequest(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("fromUserId") Long fromUserId,
            @Param("toUserId") Long toUserId, @Param("now") LocalDateTime now);

    @Select("""
            SELECT id, school_id, from_user_id, to_user_id, status, created_at
            FROM friend_request WHERE school_id=#{schoolId} AND id=#{id} FOR UPDATE
            """)
    FriendRequestRow lockRequest(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Update("""
            UPDATE friend_request SET status=#{status}, updated_at=#{now}
            WHERE school_id=#{schoolId} AND id=#{id} AND status='pending'
            """)
    int setRequestStatus(@Param("schoolId") Long schoolId, @Param("id") Long id, @Param("status") String status,
            @Param("now") LocalDateTime now);

    @Update("""
            UPDATE friend_request SET status='rejected', updated_at=#{now}
            WHERE school_id=#{schoolId} AND status='pending'
              AND ((from_user_id=#{userA} AND to_user_id=#{userB}) OR (from_user_id=#{userB} AND to_user_id=#{userA}))
            """)
    int rejectPendingBetween(@Param("schoolId") Long schoolId, @Param("userA") Long userA, @Param("userB") Long userB,
            @Param("now") LocalDateTime now);

    @Select("""
            <script>
            SELECT r.id, r.school_id, r.from_user_id, r.to_user_id, r.status, r.created_at, u.nickname AS peer_nickname
            FROM friend_request r
            JOIN unilink_user u ON u.school_id=r.school_id AND u.id=
            <choose>
              <when test="box == 'incoming'">r.from_user_id</when>
              <otherwise>r.to_user_id</otherwise>
            </choose>
            WHERE r.school_id=#{schoolId}
            <choose>
              <when test="box == 'incoming'">AND r.to_user_id=#{userId}</when>
              <otherwise>AND r.from_user_id=#{userId}</otherwise>
            </choose>
            ORDER BY r.id DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<FriendRequestRow> requests(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("box") String box, @Param("offset") int offset, @Param("limit") int limit);

    @Select("""
            <script>
            SELECT COUNT(*) FROM friend_request
            WHERE school_id=#{schoolId}
            <choose>
              <when test="box == 'incoming'">AND to_user_id=#{userId}</when>
              <otherwise>AND from_user_id=#{userId}</otherwise>
            </choose>
            </script>
            """)
    long requestCount(@Param("schoolId") Long schoolId, @Param("userId") Long userId, @Param("box") String box);

    @Select("""
            SELECT id, school_id, user_low, user_high, status, updated_at
            FROM friendship WHERE school_id=#{schoolId} AND user_low=#{userLow} AND user_high=#{userHigh}
            """)
    FriendshipRow findFriendship(@Param("schoolId") Long schoolId, @Param("userLow") Long userLow,
            @Param("userHigh") Long userHigh);

    @Select("""
            SELECT id, school_id, user_low, user_high, status, updated_at
            FROM friendship WHERE school_id=#{schoolId} AND user_low=#{userLow} AND user_high=#{userHigh} FOR UPDATE
            """)
    FriendshipRow lockFriendship(@Param("schoolId") Long schoolId, @Param("userLow") Long userLow,
            @Param("userHigh") Long userHigh);

    @Insert("""
            INSERT INTO friendship(id, school_id, user_low, user_high, status, created_at, updated_at)
            VALUES(#{id}, #{schoolId}, #{userLow}, #{userHigh}, #{status}, #{now}, #{now})
            """)
    int insertFriendship(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("userLow") Long userLow,
            @Param("userHigh") Long userHigh, @Param("status") String status, @Param("now") LocalDateTime now);

    @Update("UPDATE friendship SET status=#{status}, updated_at=#{now} WHERE school_id=#{schoolId} AND id=#{id}")
    int setFriendshipStatus(@Param("schoolId") Long schoolId, @Param("id") Long id, @Param("status") String status,
            @Param("now") LocalDateTime now);

    @Select("""
            SELECT IF(f.user_low=#{userId}, f.user_high, f.user_low) AS peer_id,
                   u.nickname AS peer_nickname, f.updated_at
            FROM friendship f
            JOIN unilink_user u ON u.school_id=f.school_id
              AND u.id=IF(f.user_low=#{userId}, f.user_high, f.user_low)
            WHERE f.school_id=#{schoolId} AND f.status='active'
              AND (f.user_low=#{userId} OR f.user_high=#{userId})
            ORDER BY f.updated_at DESC, f.id DESC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<FriendItemRow> friends(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("offset") int offset, @Param("limit") int limit);

    @Select("""
            SELECT COUNT(*) FROM friendship
            WHERE school_id=#{schoolId} AND status='active' AND (user_low=#{userId} OR user_high=#{userId})
            """)
    long friendCount(@Param("schoolId") Long schoolId, @Param("userId") Long userId);

    @Select("""
            SELECT id, blocker_id, blocked_id FROM blocklist
            WHERE school_id=#{schoolId} AND blocker_id=#{blockerId} AND blocked_id=#{blockedId}
            """)
    BlockRow findBlock(@Param("schoolId") Long schoolId, @Param("blockerId") Long blockerId,
            @Param("blockedId") Long blockedId);

    @Select("""
            SELECT COUNT(*) FROM blocklist
            WHERE school_id=#{schoolId}
              AND ((blocker_id=#{userA} AND blocked_id=#{userB}) OR (blocker_id=#{userB} AND blocked_id=#{userA}))
            """)
    long blockEither(@Param("schoolId") Long schoolId, @Param("userA") Long userA, @Param("userB") Long userB);

    @Insert("""
            INSERT INTO blocklist(id, school_id, blocker_id, blocked_id, created_at, updated_at)
            VALUES(#{id}, #{schoolId}, #{blockerId}, #{blockedId}, #{now}, #{now})
            """)
    int insertBlock(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("blockerId") Long blockerId,
            @Param("blockedId") Long blockedId, @Param("now") LocalDateTime now);

    @Delete("DELETE FROM blocklist WHERE school_id=#{schoolId} AND blocker_id=#{blockerId} AND blocked_id=#{blockedId}")
    int deleteBlock(@Param("schoolId") Long schoolId, @Param("blockerId") Long blockerId,
            @Param("blockedId") Long blockedId);

    @Select("""
            SELECT b.id, b.blocked_id AS peer_id, u.nickname AS peer_nickname, b.created_at
            FROM blocklist b
            JOIN unilink_user u ON u.school_id=b.school_id AND u.id=b.blocked_id
            WHERE b.school_id=#{schoolId} AND b.blocker_id=#{userId}
            ORDER BY b.id DESC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<BlockItemRow> blocks(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("offset") int offset, @Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM blocklist WHERE school_id=#{schoolId} AND blocker_id=#{userId}")
    long blockCount(@Param("schoolId") Long schoolId, @Param("userId") Long userId);

    @Select("""
            SELECT id, school_id, user_low, user_high, created_at, updated_at
            FROM conversation WHERE school_id=#{schoolId} AND user_low=#{userLow} AND user_high=#{userHigh} FOR UPDATE
            """)
    ConversationRow lockPair(@Param("schoolId") Long schoolId, @Param("userLow") Long userLow,
            @Param("userHigh") Long userHigh);

    @Select("""
            SELECT id, school_id, user_low, user_high, created_at, updated_at
            FROM conversation WHERE school_id=#{schoolId} AND id=#{id} FOR UPDATE
            """)
    ConversationRow lockById(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("""
            SELECT id, school_id, user_low, user_high, created_at, updated_at
            FROM conversation WHERE school_id=#{schoolId} AND id=#{id}
            """)
    ConversationRow findById(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Insert("""
            INSERT INTO conversation(id, school_id, user_low, user_high, created_at, updated_at)
            VALUES(#{id}, #{schoolId}, #{userLow}, #{userHigh}, #{now}, #{now})
            """)
    int insertConversation(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("userLow") Long userLow,
            @Param("userHigh") Long userHigh, @Param("now") LocalDateTime now);

    @Update("UPDATE conversation SET updated_at=#{now} WHERE school_id=#{schoolId} AND id=#{id}")
    int touchConversation(@Param("schoolId") Long schoolId, @Param("id") Long id, @Param("now") LocalDateTime now);

    @Select("""
            SELECT c.id,
                   IF(c.user_low=#{userId}, c.user_high, c.user_low) AS peer_id,
                   u.nickname AS peer_nickname,
                   (SELECT m.content FROM chat_message m
                     WHERE m.school_id=c.school_id AND m.conversation_id=c.id
                     ORDER BY m.id DESC LIMIT 1) AS last_content,
                   (SELECT m.created_at FROM chat_message m
                     WHERE m.school_id=c.school_id AND m.conversation_id=c.id
                     ORDER BY m.id DESC LIMIT 1) AS last_at
            FROM conversation c
            JOIN unilink_user u ON u.school_id=c.school_id
              AND u.id=IF(c.user_low=#{userId}, c.user_high, c.user_low)
            WHERE c.school_id=#{schoolId} AND (c.user_low=#{userId} OR c.user_high=#{userId})
            ORDER BY c.updated_at DESC, c.id DESC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<ConversationListRow> conversations(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("offset") int offset, @Param("limit") int limit);

    @Select("""
            SELECT COUNT(*) FROM conversation
            WHERE school_id=#{schoolId} AND (user_low=#{userId} OR user_high=#{userId})
            """)
    long conversationCount(@Param("schoolId") Long schoolId, @Param("userId") Long userId);

    @Insert("""
            INSERT INTO chat_message(id, school_id, conversation_id, sender_id, content, created_at)
            VALUES(#{id}, #{schoolId}, #{conversationId}, #{senderId}, #{content}, #{now})
            """)
    int insertMessage(@Param("id") Long id, @Param("schoolId") Long schoolId,
            @Param("conversationId") Long conversationId, @Param("senderId") Long senderId,
            @Param("content") String content, @Param("now") LocalDateTime now);

    @Select("""
            SELECT id, conversation_id, sender_id, content, created_at
            FROM chat_message
            WHERE school_id=#{schoolId} AND conversation_id=#{conversationId} AND sender_id=#{senderId}
            ORDER BY id DESC LIMIT 1
            """)
    MessageRow lastOwn(@Param("schoolId") Long schoolId, @Param("conversationId") Long conversationId,
            @Param("senderId") Long senderId);

    @Select("""
            SELECT COUNT(*) FROM chat_message
            WHERE school_id=#{schoolId} AND conversation_id=#{conversationId}
              AND sender_id=#{senderId} AND id > #{afterId}
            """)
    long repliesAfter(@Param("schoolId") Long schoolId, @Param("conversationId") Long conversationId,
            @Param("senderId") Long senderId, @Param("afterId") Long afterId);

    @Select("SELECT COUNT(*) FROM chat_message WHERE school_id=#{schoolId} AND conversation_id=#{conversationId}")
    long messageCount(@Param("schoolId") Long schoolId, @Param("conversationId") Long conversationId);

    @Select("""
            <script>
            SELECT m.id, m.conversation_id, m.sender_id, m.content, m.created_at, u.nickname AS sender_nickname
            FROM chat_message m
            JOIN unilink_user u ON u.id=m.sender_id AND u.school_id=m.school_id
            WHERE m.school_id=#{schoolId} AND m.conversation_id=#{conversationId}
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
    List<MessageRow> messages(@Param("schoolId") Long schoolId, @Param("conversationId") Long conversationId,
            @Param("beforeId") Long beforeId, @Param("afterId") Long afterId, @Param("limit") int limit);

    @Select("SELECT id, conversation_id, topics FROM icebreaker_card WHERE school_id=#{schoolId} AND conversation_id=#{conversationId}")
    IceRow ice(@Param("schoolId") Long schoolId, @Param("conversationId") Long conversationId);

    @Insert("""
            INSERT INTO icebreaker_card(id, school_id, conversation_id, topics, created_at, updated_at)
            VALUES(#{id}, #{schoolId}, #{conversationId}, #{topics}, #{now}, #{now})
            """)
    int insertIce(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("conversationId") Long conversationId,
            @Param("topics") String topics, @Param("now") LocalDateTime now);

    @Select("""
            SELECT p.title
            FROM post p
            JOIN post_member a ON a.school_id=p.school_id AND a.post_id=p.id AND a.user_id=#{userA}
            JOIN post_member b ON b.school_id=p.school_id AND b.post_id=p.id AND b.user_id=#{userB}
            WHERE p.school_id=#{schoolId} AND p.type='buddy' AND p.hidden=0
            GROUP BY p.title
            ORDER BY MAX(p.id) DESC
            LIMIT 2
            """)
    List<String> sharedBuddyTitles(@Param("schoolId") Long schoolId, @Param("userA") Long userA,
            @Param("userB") Long userB);

    @Select("""
            SELECT DISTINCT p.category
            FROM post p
            JOIN post_member mine ON mine.school_id=p.school_id AND mine.post_id=p.id AND mine.user_id=#{userA}
            WHERE p.school_id=#{schoolId} AND p.type='buddy' AND p.hidden=0 AND p.category IS NOT NULL
              AND p.category IN (
                SELECT p2.category FROM post p2
                JOIN post_member other ON other.school_id=p2.school_id AND other.post_id=p2.id AND other.user_id=#{userB}
                WHERE p2.school_id=#{schoolId} AND p2.type='buddy' AND p2.hidden=0 AND p2.category IS NOT NULL
              )
            LIMIT 4
            """)
    List<String> sharedCategories(@Param("schoolId") Long schoolId, @Param("userA") Long userA,
            @Param("userB") Long userB);

    @Select("""
            SELECT c.id, lu.nickname AS low_nickname, hu.nickname AS high_nickname,
                   (SELECT m.content FROM chat_message m
                     WHERE m.school_id=c.school_id AND m.conversation_id=c.id
                     ORDER BY m.id DESC LIMIT 1) AS last_content,
                   (SELECT m.created_at FROM chat_message m
                     WHERE m.school_id=c.school_id AND m.conversation_id=c.id
                     ORDER BY m.id DESC LIMIT 1) AS last_at,
                   (SELECT COUNT(*) FROM chat_message m
                     WHERE m.school_id=c.school_id AND m.conversation_id=c.id) AS message_count
            FROM conversation c
            JOIN unilink_user lu ON lu.school_id=c.school_id AND lu.id=c.user_low
            JOIN unilink_user hu ON hu.school_id=c.school_id AND hu.id=c.user_high
            WHERE c.school_id=#{schoolId}
            ORDER BY c.updated_at DESC, c.id DESC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<AdminConversationRow> adminConversations(@Param("schoolId") Long schoolId, @Param("offset") int offset,
            @Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM conversation WHERE school_id=#{schoolId}")
    long adminConversationCount(@Param("schoolId") Long schoolId);

    @Select("""
            SELECT f.id, f.user_low, f.user_high, f.status, f.updated_at,
                   lu.nickname AS low_nickname, hu.nickname AS high_nickname
            FROM friendship f
            JOIN unilink_user lu ON lu.school_id=f.school_id AND lu.id=f.user_low
            JOIN unilink_user hu ON hu.school_id=f.school_id AND hu.id=f.user_high
            WHERE f.school_id=#{schoolId}
            ORDER BY f.updated_at DESC, f.id DESC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<AdminFriendRow> adminFriends(@Param("schoolId") Long schoolId, @Param("offset") int offset,
            @Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM friendship WHERE school_id=#{schoolId}")
    long adminFriendCount(@Param("schoolId") Long schoolId);

    @Select("""
            SELECT b.id, b.blocker_id, b.blocked_id, b.created_at,
                   bu.nickname AS blocker_nickname, du.nickname AS blocked_nickname
            FROM blocklist b
            JOIN unilink_user bu ON bu.school_id=b.school_id AND bu.id=b.blocker_id
            JOIN unilink_user du ON du.school_id=b.school_id AND du.id=b.blocked_id
            WHERE b.school_id=#{schoolId}
            ORDER BY b.id DESC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<AdminBlockRow> adminBlocks(@Param("schoolId") Long schoolId, @Param("offset") int offset,
            @Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM blocklist WHERE school_id=#{schoolId}")
    long adminBlockCount(@Param("schoolId") Long schoolId);
}
