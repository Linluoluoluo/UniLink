package com.unilink.server.dto;

import java.time.LocalDateTime;
import lombok.Data;

@Data
public class VerificationVO {

    private Long id;

    private Long userId;

    private String nickname;

    private String realName;

    private String type;

    private String status;

    private String content;

    private Long schoolId;

    private String schoolName;

    private Long reviewerId;

    private LocalDateTime createdAt;
}
