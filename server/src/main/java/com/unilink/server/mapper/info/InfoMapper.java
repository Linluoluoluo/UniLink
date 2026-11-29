package com.unilink.server.mapper.info;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.unilink.server.entity.info.InfoModels.*;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface InfoMapper extends BaseMapper<InfoItem> {
    String FILTER = """
        FROM info_item i
        WHERE i.school_id=#{schoolId}
        <if test="!admin">AND i.hidden=FALSE</if>
        <if test="category != null and category != ''">AND i.category=#{category}</if>
        <if test="keyword != null and keyword != ''">AND (i.title LIKE CONCAT('%',#{keyword},'%') OR i.source LIKE CONCAT('%',#{keyword},'%') OR i.content LIKE CONCAT('%',#{keyword},'%'))</if>
        <if test="favoriteOf != null">AND EXISTS (SELECT 1 FROM info_favorite f WHERE f.school_id=i.school_id AND f.info_id=i.id AND f.user_id=#{favoriteOf})</if>
        """;

    @Select("<script>SELECT i.* " + FILTER + " ORDER BY i.pinned DESC,i.published_at DESC,i.id DESC LIMIT #{limit} OFFSET #{offset}</script>")
    List<InfoItem> items(@Param("schoolId") Long schoolId, @Param("category") String category,
            @Param("keyword") String keyword, @Param("favoriteOf") Long favoriteOf, @Param("admin") boolean admin,
            @Param("offset") int offset, @Param("limit") int limit);

    @Select("<script>SELECT COUNT(*) " + FILTER + "</script>")
    long count(@Param("schoolId") Long schoolId, @Param("category") String category,
            @Param("keyword") String keyword, @Param("favoriteOf") Long favoriteOf, @Param("admin") boolean admin);

    @Select("SELECT * FROM info_item WHERE school_id=#{schoolId} AND id=#{id}")
    InfoItem item(@Param("schoolId") Long schoolId, @Param("id") Long id);

    @Select("<script>SELECT info_id FROM info_favorite WHERE school_id=#{schoolId} AND user_id=#{userId}"
            + " AND info_id IN <foreach collection='ids' item='iid' open='(' separator=',' close=')'>#{iid}</foreach></script>")
    List<Long> favoritedIds(@Param("schoolId") Long schoolId, @Param("userId") Long userId, @Param("ids") List<Long> ids);

    @Insert("INSERT INTO info_favorite(id,school_id,info_id,user_id,created_at) VALUES(#{id},#{schoolId},#{infoId},#{userId},#{now})")
    int insertFavorite(@Param("id") Long id, @Param("schoolId") Long schoolId, @Param("infoId") Long infoId,
            @Param("userId") Long userId, @Param("now") LocalDateTime now);

    @Delete("DELETE FROM info_favorite WHERE school_id=#{schoolId} AND info_id=#{infoId} AND user_id=#{userId}")
    int deleteFavorite(@Param("schoolId") Long schoolId, @Param("infoId") Long infoId, @Param("userId") Long userId);

    @Delete("DELETE FROM info_favorite WHERE school_id=#{schoolId} AND info_id=#{infoId}")
    int deleteFavorites(@Param("schoolId") Long schoolId, @Param("infoId") Long infoId);

    @Update("UPDATE info_item SET favorite_count=GREATEST(favorite_count+#{delta},0),updated_at=#{now} WHERE school_id=#{schoolId} AND id=#{id}")
    int addFavoriteCount(@Param("schoolId") Long schoolId, @Param("id") Long id, @Param("delta") int delta,
            @Param("now") LocalDateTime now);

    @Select("SELECT identity FROM unilink_user WHERE school_id=#{schoolId} AND id=#{userId}")
    String identity(@Param("schoolId") Long schoolId, @Param("userId") Long userId);

    @Select("SELECT id,type,title,location_text,activity_time time,joined_count,capacity FROM post"
            + " WHERE school_id=#{schoolId} AND type='buddy' AND hidden=FALSE AND status='recruiting' AND activity_time>#{now}"
            + " ORDER BY activity_time,id LIMIT #{limit}")
    List<MomentRow> recruitingBuddies(@Param("schoolId") Long schoolId, @Param("now") LocalDateTime now, @Param("limit") int limit);

    @Select("SELECT id,type,title,location_text,activity_time time,joined_count,capacity FROM post"
            + " WHERE school_id=#{schoolId} AND type='reunion' AND hidden=FALSE AND status IN ('recruiting','full') AND activity_time>#{now}"
            + " ORDER BY activity_time,id LIMIT #{limit}")
    List<MomentRow> activeReunions(@Param("schoolId") Long schoolId, @Param("now") LocalDateTime now, @Param("limit") int limit);

    /** 胶囊解锁前不可见：与地图列表使用同一可见规则 */
    @Select("SELECT id,'map' type,title,COALESCE(location_name,location_text) location_text,"
            + "COALESCE(capsule_visible_at,created_at) time,NULL joined_count,NULL capacity FROM post"
            + " WHERE school_id=#{schoolId} AND type='map' AND hidden=FALSE AND status!='ended'"
            + " AND (visibility_mode='normal' OR (visibility_mode='capsule' AND capsule_visible_at<=#{now}))"
            + " ORDER BY COALESCE(capsule_visible_at,created_at) DESC,id DESC LIMIT #{limit}")
    List<MomentRow> recentMapPosts(@Param("schoolId") Long schoolId, @Param("now") LocalDateTime now, @Param("limit") int limit);
}
