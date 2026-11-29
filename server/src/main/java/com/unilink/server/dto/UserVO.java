package com.unilink.server.dto;

import lombok.Data;

@Data
public class UserVO {

    private Long id;

    private String nickname;

    private String email;

    private String verifiedEmail;

    private String identity;

    private String authStatus;

    private String authType;

    private Long schoolId;

    private String schoolName;

    private String role;

    private String college;

    private String academy;

    private String major;

    private String grade;

    private String avatar;

    private Boolean hasPassword;

    private Boolean profileInitialized;
}
