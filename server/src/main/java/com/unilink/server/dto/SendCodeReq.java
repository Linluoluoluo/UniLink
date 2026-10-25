package com.unilink.server.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class SendCodeReq {

    @Email
    private String email;

    private Boolean allocateDemoMailbox;

    @NotBlank
    @Pattern(regexp = "register|login|verify", message = "无效的验证码场景")
    private String scene;

    @AssertTrue(message = "邮箱或测试邮箱申请参数无效")
    public boolean isEmailValidOrAllocate() {
        if (Boolean.TRUE.equals(allocateDemoMailbox)) {
            return "register".equals(scene) && (email == null || email.isBlank());
        }
        return email != null && !email.isBlank();
    }
}
