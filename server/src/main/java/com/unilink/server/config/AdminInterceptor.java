package com.unilink.server.config;

import com.unilink.server.common.AuthErrorCode;
import com.unilink.server.common.BizException;
import com.unilink.server.common.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;

public class AdminInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        if (!"admin".equals(UserContext.getRole())) {
            throw new BizException(AuthErrorCode.ADMIN_REQUIRED);
        }
        return true;
    }
}
