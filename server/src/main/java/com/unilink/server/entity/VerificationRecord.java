package com.unilink.server.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("verification_record")
public class VerificationRecord extends BaseEntity {

    private Long userId;

    private String type;

    private String status;

    private String content;

    private Long schoolId;

    private Long reviewerId;
}
