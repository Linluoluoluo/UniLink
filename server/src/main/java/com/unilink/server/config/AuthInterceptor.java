package com.unilink.server.config;

import com.unilink.server.common.BizException;
import com.unilink.server.common.ErrorCode;
import com.unilink.server.common.TokenUtil;
import com.unilink.server.common.UserContext;
import com.unilink.server.entity.User;
import com.unilink.server.mapper.UserMapper;
import com.unilink.server.service.UserModerationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;

public class AuthInterceptor implements HandlerInterceptor {

    private final UserMapper userMapper;
    private final String tokenSecret;

    public AuthInterceptor(UserMapper userMapper, String tokenSecret) {
        this.userMapper = userMapper;
        this.tokenSecret = tokenSecret;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        Long userId = TokenUtil.parseUserId(header.substring(7).trim(), tokenSecret);
        if (userId == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        if (UserModerationService.active(user.getBannedUntil(), UserModerationService.now())) {
            // 用 40100 让前台清掉 token 回到登录页，提示里带上封禁期限与原因。
            throw new BizException(ErrorCode.UNAUTHORIZED,
                    UserModerationService.bannedMessage(user.getBannedUntil(), user.getModerationNote()));
        }
        UserContext.set(user.getId(), user.getSchoolId(), user.getRole(), user.getAuthStatus());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
            Exception ex) {
        UserContext.clear();
    }
}
