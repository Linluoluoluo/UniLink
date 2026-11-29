package com.unilink.server.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegisterReq {

    @NotBlank
    @Email
    private String email;

    @NotBlank
    @Pattern(regexp = "\\d{6}", message = "验证码为 6 位数字")
    private String code;

    @Size(max = 32)
    private String nickname;

    @Size(max = 32)
    private String realName;

    @Size(max = 64)
    private String password;
}
