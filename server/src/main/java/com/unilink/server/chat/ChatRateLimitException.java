package com.unilink.server.chat;

import com.unilink.server.dto.chat.ChatDtos.SendLimitVO;

public class ChatRateLimitException extends RuntimeException {

    private final SendLimitVO limit;

    public ChatRateLimitException(SendLimitVO limit) {
        super(ChatErrorCode.RATE_LIMIT.getMsg());
        this.limit = limit;
    }

    public int code() {
        return ChatErrorCode.RATE_LIMIT.getCode();
    }

    public SendLimitVO limit() {
        return limit;
    }
}
