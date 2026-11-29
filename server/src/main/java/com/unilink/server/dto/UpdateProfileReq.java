package com.unilink.server.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdateProfileReq {

    @NotBlank
    @Size(max = 32)
    private String nickname;

    @Size(max = 1600000, message = "头像图片过大")
    private String avatar;

    @Size(max = 64)
    private String college;

    @Size(max = 64)
    private String academy;

    @Size(max = 64)
    private String major;

    @Size(max = 32)
    private String grade;
}
