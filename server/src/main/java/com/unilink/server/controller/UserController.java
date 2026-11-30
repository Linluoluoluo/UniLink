package com.unilink.server.controller;

import com.unilink.server.common.R;
import com.unilink.server.common.UserContext;
import com.unilink.server.dto.NicknameReq;
import com.unilink.server.dto.UpdatePasswordReq;
import com.unilink.server.dto.UpdateProfileReq;
import com.unilink.server.dto.UserCardVO;
import com.unilink.server.dto.UserVO;
import com.unilink.server.service.UserCardService;
import com.unilink.server.service.UserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/user")
public class UserController {

    private final UserService userService;
    private final UserCardService cardService;

    public UserController(UserService userService, UserCardService cardService) {
        this.userService = userService;
        this.cardService = cardService;
    }

    /** 同校同学的公开名片（点头像查看）。 */
    @GetMapping("/{id}/card")
    public R<UserCardVO> card(@PathVariable Long id) {
        return R.ok(cardService.card(id));
    }

    @PutMapping("/nickname")
    public R<UserVO> updateNickname(@Valid @RequestBody NicknameReq req) {
        return R.ok(userService.updateNickname(UserContext.requireUserId(), req.getNickname()));
    }

    @PutMapping("/profile")
    public R<UserVO> updateProfile(@Valid @RequestBody UpdateProfileReq req) {
        return R.ok(userService.updateProfile(UserContext.requireUserId(), req));
    }

    @PutMapping("/password")
    public R<UserVO> updatePassword(@Valid @RequestBody UpdatePasswordReq req) {
        return R.ok(userService.updatePassword(UserContext.requireUserId(), req));
    }
}
