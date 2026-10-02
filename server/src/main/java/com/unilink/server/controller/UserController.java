package com.unilink.server.controller;

import com.unilink.server.common.R;
import com.unilink.server.common.UserContext;
import com.unilink.server.dto.NicknameReq;
import com.unilink.server.dto.UserVO;
import com.unilink.server.service.UserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/user")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PutMapping("/nickname")
    public R<UserVO> updateNickname(@Valid @RequestBody NicknameReq req) {
        return R.ok(userService.updateNickname(UserContext.requireUserId(), req.getNickname()));
    }
}
