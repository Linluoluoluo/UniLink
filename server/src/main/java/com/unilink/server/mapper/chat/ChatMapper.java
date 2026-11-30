package com.unilink.server.mapper.chat;

import com.unilink.server.entity.chat.ChatModels.AdminBlockRow;
import com.unilink.server.entity.chat.ChatModels.AdminConversationRow;
import com.unilink.server.entity.chat.ChatModels.BlockItemRow;
import com.unilink.server.entity.chat.ChatModels.BlockRow;
import com.unilink.server.entity.chat.ChatModels.ConversationListRow;
import com.unilink.server.entity.chat.ChatModels.ConversationRow;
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

    String PEER_COLUMNS = "id, school_id, nickname, avatar, college, academy, major, auth_status, role";
    String CONVERSATION_COLUMNS = "id, school_id, user_low, user_high, request_state, initiator_id, low_read_id, high_read_id, created_at, updated_at";

    @Select("SELECT " + PEER_COLUMNS + " FROM unilink_user WHERE id=#{id}")
    Peer userById(@Param("id") Long id);

    @Select("SELECT " + PEER_COLUMNS + " FROM unilink_user WHERE school_id=#{schoolId} AND id=#{id}")
    Peer peer(@Param("schoolId") Long schoolId, @Param("id") Long id);

    // ---- 拉黑 ----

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

    // ---- 会话 ----

    @Select("SELECT " + CONVERSATION_COLUMNS + " FROM conversation WHERE school_id=#{schoolId} AND user_low=#{userLow} AND user_high=#{userHigh} FOR UPDATE")
    ConversationRow lockPair(@Param("schoolId") Long schoolId, @Param("userLow") Long userLow,
            @Param("userHigh") Long userHigh);

    @Select("SELECT " + CONVERSATION_COLUMNS + " FROM conversation WHERE school_id=#{schoolId} AND id=#{id} FOR UPDATE")
    ConversationRow lockById(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("SELECT " + CONVERSATION_COLUMNS + " FROM conversation WHERE school_id=#{schoolId} AND id=#{id}")
    ConversationRow findById(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Insert("""
            INSERT INTO conversation(id, school_id, user_low, user_high, created_at, updated_at)
            VALUES(#{id}, #{schoolId}, #{userLow}, #{userHigh}, #{now}, #{now})
            """)
    int insertConversation(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("userLow") Long userLow,
            @Param("userHigh") Long userHigh, @Param("now") LocalDateTime now);

    @Update("UPDATE conversation SET updated_at=#{now} WHERE school_id=#{schoolId} AND id=#{id}")
    int touchConversation(@Param("schoolId") Long schoolId, @Param("id") Long id, @Param("now") LocalDateTime now);

    /** 会话列表：附带对方头像、陌生人确认状态，以及我在该会话的未读条数；还没发过消息的空会话不展示。 */
    @Select("""
            SELECT c.id,
                   IF(c.user_low=#{userId}, c.user_high, c.user_low) AS peer_id,
                   u.nickname AS peer_nickname, u.avatar AS peer_avatar,
                   c.request_state, c.initiator_id,
                   (SELECT m.content FROM chat_message m
                     WHERE m.school_id=c.school_id AND m.conversation_id=c.id
                     ORDER BY m.id DESC LIMIT 1) AS last_content,
                   (SELECT m.created_at FROM chat_message m
                     WHERE m.school_id=c.school_id AND m.conversation_id=c.id
                     ORDER BY m.id DESC LIMIT 1) AS last_at,
                   (SELECT COUNT(*) FROM chat_message m
                     WHERE m.school_id=c.school_id AND m.conversation_id=c.id AND m.sender_id<>#{userId}
                       AND m.id > IF(c.user_low=#{userId}, c.low_read_id, c.high_read_id)) AS unread_count
            FROM conversation c
            JOIN unilink_user u ON u.school_id=c.school_id
              AND u.id=IF(c.user_low=#{userId}, c.user_high, c.user_low)
            WHERE c.school_id=#{schoolId} AND (c.user_low=#{userId} OR c.user_high=#{userId})
              AND EXISTS (SELECT 1 FROM chat_message e WHERE e.school_id=c.school_id AND e.conversation_id=c.id)
            ORDER BY c.updated_at DESC, c.id DESC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<ConversationListRow> conversations(@Param("schoolId") Long schoolId, @Param("userId") Long userId,
            @Param("offset") int offset, @Param("limit") int limit);

    @Select("""
            SELECT COUNT(*) FROM conversation c
            WHERE c.school_id=#{schoolId} AND (c.user_low=#{userId} OR c.user_high=#{userId})
              AND EXISTS (SELECT 1 FROM chat_message e WHERE e.school_id=c.school_id AND e.conversation_id=c.id)
            """)
    long visibleConversationCount(@Param("schoolId") Long schoolId, @Param("userId") Long userId);

    // ---- 未读 ----

    /** 所有会话里别人发给我、且在我已读位置之后的消息数，用于底栏「消息」红点。 */
    @Select("""
            SELECT COUNT(*) FROM chat_message m
            JOIN conversation c ON c.school_id=m.school_id AND c.id=m.conversation_id
            WHERE c.school_id=#{schoolId} AND (c.user_low=#{userId} OR c.user_high=#{userId})
              AND m.sender_id<>#{userId}
              AND m.id > IF(c.user_low=#{userId}, c.low_read_id, c.high_read_id)
            """)
    long unreadTotal(@Param("schoolId") Long schoolId, @Param("userId") Long userId);

    @Update("UPDATE conversation SET low_read_id=GREATEST(low_read_id, #{messageId}) WHERE school_id=#{schoolId} AND id=#{id}")
    int markLowRead(@Param("schoolId") Long schoolId, @Param("id") Long id, @Param("messageId") Long messageId);

    @Update("UPDATE conversation SET high_read_id=GREATEST(high_read_id, #{messageId}) WHERE school_id=#{schoolId} AND id=#{id}")
    int markHighRead(@Param("schoolId") Long schoolId, @Param("id") Long id, @Param("messageId") Long messageId);

    @Select("SELECT COALESCE(MAX(id), 0) FROM chat_message WHERE school_id=#{schoolId} AND conversation_id=#{conversationId}")
    long latestMessageId(@Param("schoolId") Long schoolId, @Param("conversationId") Long conversationId);

    // ---- 消息 ----

    @Insert("""
            INSERT INTO chat_message(id, school_id, conversation_id, sender_id, content, image_url, created_at)
            VALUES(#{id}, #{schoolId}, #{conversationId}, #{senderId}, #{content}, #{imageUrl}, #{now})
            """)
    int insertMessage(@Param("id") Long id, @Param("schoolId") Long schoolId,
            @Param("conversationId") Long conversationId, @Param("senderId") Long senderId,
            @Param("content") String content, @Param("imageUrl") String imageUrl, @Param("now") LocalDateTime now);

    @Select("""
            <script>
            SELECT m.id, m.conversation_id, m.sender_id, m.content, m.image_url, m.created_at, u.nickname AS sender_nickname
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

    // ---- 后台 ----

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
