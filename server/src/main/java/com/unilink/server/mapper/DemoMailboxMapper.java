package com.unilink.server.mapper;

import com.unilink.server.dto.DemoMailboxAdminVO;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface DemoMailboxMapper {

    @Update("UPDATE demo_mailbox SET email=#{email}, created_at=#{createdAt} "
            + "WHERE slot=#{slot} AND email IS NULL")
    int claim(@Param("slot") int slot, @Param("email") String email,
            @Param("createdAt") LocalDateTime createdAt);

    @Select("SELECT slot FROM demo_mailbox WHERE email=#{email}")
    Integer slotForEmail(@Param("email") String email);

    @Select("SELECT d.slot, d.email, u.nickname FROM demo_mailbox d "
            + "LEFT JOIN unilink_user u ON u.email=d.email ORDER BY d.slot")
    List<DemoMailboxAdminVO> listAssignments();
}
