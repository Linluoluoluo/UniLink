package com.unilink.server.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("verification_code")
public class VerificationCode extends BaseEntity {

    private String email;

    private String scene;

    private String code;

    private LocalDateTime expiresAt;

    private Integer used;
}
