package com.unilink.server.mapper.chat;
import com.unilink.server.entity.chat.ConversationGate;
import com.unilink.server.entity.chat.ChatModels.MessageRow;
import com.unilink.server.entity.buddy.BuddyModels.Post;
import org.apache.ibatis.annotations.*;
@Mapper public interface ChatFlowMapper {
 @Select("SELECT * FROM conversation WHERE school_id=#{s} AND id=#{id}") ConversationGate gate(@Param("s")long s,@Param("id")long id);
 @Update("UPDATE conversation SET request_state=#{state},initiator_id=COALESCE(initiator_id,#{user}) WHERE school_id=#{s} AND id=#{id}") void state(@Param("s")long s,@Param("id")long id,@Param("state")String state,@Param("user")long user);
 @Select("SELECT * FROM post WHERE school_id=#{s} AND id=#{id} AND type IN ('buddy','reunion') AND hidden=FALSE") Post post(@Param("s")long s,@Param("id")long id);
 @Update("UPDATE conversation SET context_post_id=#{post},context_title=#{title},context_summary=#{summary} WHERE school_id=#{s} AND id=#{id} AND request_state='new'") void attach(@Param("s")long s,@Param("id")long id,@Param("post")long post,@Param("title")String title,@Param("summary")String summary);
 @Select("SELECT id,conversation_id,sender_id,content,created_at,group_id FROM chat_message WHERE school_id=#{s} AND sender_id=#{user} AND client_id=#{key}") MessageRow delivered(@Param("s")long s,@Param("user")long user,@Param("key")String key);
 @Select("SELECT id,group_id,sender_id,content,created_at FROM chat_message WHERE school_id=#{s} AND sender_id=#{user} AND client_id=#{key}") com.unilink.server.entity.group.GroupModels.MessageRow groupDelivered(@Param("s")long s,@Param("user")long user,@Param("key")String key);
 @Update("UPDATE chat_message SET client_id=#{key} WHERE school_id=#{s} AND id=#{id}") void client(@Param("s")long s,@Param("id")long id,@Param("key")String key);
 @Update("UPDATE chat_group_member SET muted=#{muted} WHERE school_id=#{s} AND group_id=#{id} AND user_id=#{user}") int mute(@Param("s")long s,@Param("id")long id,@Param("user")long user,@Param("muted")boolean muted);
 @Select("SELECT muted FROM chat_group_member WHERE school_id=#{s} AND group_id=#{id} AND user_id=#{user}") Boolean muted(@Param("s")long s,@Param("id")long id,@Param("user")long user);
}
