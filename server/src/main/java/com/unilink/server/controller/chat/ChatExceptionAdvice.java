package com.unilink.server.controller.chat;

import com.unilink.server.chat.ChatRateLimitException;
import com.unilink.server.common.R;
import com.unilink.server.dto.chat.ChatDtos.SendLimitVO;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class ChatExceptionAdvice {

    @ExceptionHandler(ChatRateLimitException.class)
    public R<SendLimitVO> handle(ChatRateLimitException exception) {
        return R.fail(exception.code(), exception.getMessage(), exception.limit());
    }
}
