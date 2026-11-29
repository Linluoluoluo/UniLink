package com.unilink.server.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PasswordLoginReq {

    @NotBlank
    @Email
    private String email;

    @NotBlank
    @Size(min = 6, max = 64, message = "密码长度需为 6 至 64 位")
    private String password;
}
