package com.unilink.server.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("unilink_user")
public class User extends BaseEntity {

    private Long schoolId;

    private String email;

    private String verifiedEmail;

    private String nickname;

    private String realName;

    private String identity;

    private String authStatus;

    private String authType;

    private String role;

    private String college;

    private String academy;

    private String major;

    private String grade;

    private String avatar;

    private String passwordHash;

    private Boolean profileInitialized;

    /** 封号到期时间；为空或已过期表示未封号。只通过 UserModerationMapper 显式更新。 */
    private LocalDateTime bannedUntil;

    /** 禁言到期时间；为空或已过期表示未禁言。只通过 UserModerationMapper 显式更新。 */
    private LocalDateTime mutedUntil;

    private String moderationNote;
}
