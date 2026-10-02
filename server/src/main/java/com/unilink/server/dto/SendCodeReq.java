package com.unilink.server.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class SendCodeReq {

    @NotBlank
    @Email
    private String email;

    @NotBlank
    @Pattern(regexp = "register|login|verify", message = "无效的验证码场景")
    private String scene;
}
