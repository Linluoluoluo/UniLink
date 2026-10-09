package com.unilink.server.config;

import com.unilink.server.mapper.UserMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final UserMapper userMapper;

    @Value("${auth.token-secret}")
    private String tokenSecret;

    public WebMvcConfig(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AuthInterceptor(userMapper, tokenSecret))
                .addPathPatterns("/**")
                .excludePathPatterns("/health", "/schools", "/auth/code", "/auth/register", "/auth/login", "/ws/**");
        registry.addInterceptor(new AdminInterceptor())
                .addPathPatterns("/admin/**");
    }
}
