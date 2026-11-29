package com.unilink.server.controller;

import com.unilink.server.common.R;
import com.unilink.server.common.UserContext;
import com.unilink.server.dto.EmailVerifyReq;
import com.unilink.server.dto.DemoMailboxCodeVO;
import com.unilink.server.dto.LoginReq;
import com.unilink.server.dto.LoginVO;
import com.unilink.server.dto.ManualVerifyReq;
import com.unilink.server.dto.PasswordLoginReq;
import com.unilink.server.dto.RegisterReq;
import com.unilink.server.dto.ResetPasswordReq;
import com.unilink.server.dto.SendCodeReq;
import com.unilink.server.dto.UserVO;
import com.unilink.server.service.AuthService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/code")
    public R<?> sendCode(@Valid @RequestBody SendCodeReq req) {
        if (Boolean.TRUE.equals(req.getAllocateDemoMailbox())) {
            DemoMailboxCodeVO result = authService.allocateDemoMailboxAndSendCode();
            return R.ok(result);
        }
        String devCode = authService.sendCode(req.getEmail(), req.getScene());
        return devCode == null ? R.ok() : R.ok(Map.of("devCode", devCode));
    }

    @PostMapping("/register")
    public R<LoginVO> register(@Valid @RequestBody RegisterReq req) {
        return R.ok(authService.register(req));
    }

    @PostMapping("/login")
    public R<LoginVO> login(@Valid @RequestBody LoginReq req) {
        return R.ok(authService.login(req));
    }

    @PostMapping("/login-password")
    public R<LoginVO> loginByPassword(@Valid @RequestBody PasswordLoginReq req) {
        return R.ok(authService.loginByPassword(req));
    }

    @PostMapping("/reset-password")
    public R<LoginVO> resetPassword(@Valid @RequestBody ResetPasswordReq req) {
        return R.ok(authService.resetPasswordByCode(req));
    }

    @PostMapping("/email-verify")
    public R<UserVO> emailVerify(@Valid @RequestBody EmailVerifyReq req) {
        return R.ok(authService.emailVerify(UserContext.requireUserId(), req));
    }

    @PostMapping("/manual-verify")
    public R<UserVO> manualVerify(@Valid @RequestBody ManualVerifyReq req) {
        return R.ok(authService.manualVerify(UserContext.requireUserId(), req));
    }

    @GetMapping("/me")
    public R<UserVO> me() {
        return R.ok(authService.me(UserContext.requireUserId()));
    }
}
