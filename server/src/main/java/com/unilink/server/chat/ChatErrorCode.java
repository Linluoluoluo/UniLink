package com.unilink.server.chat;

import com.unilink.server.common.BizError;

public enum ChatErrorCode implements BizError {

    SELF(30201, "不能对自己操作"),
    PEER_NOT_FOUND(30202, "对方不在本校或未完成认证"),
    BLOCKED(30207, "已被拉黑，无法发送消息"),
    RATE_LIMIT(30208, "陌生人只能先发一条，等对方确认后才能继续聊"),
    CONVERSATION_NOT_FOUND(30209, "会话不存在"),
    NOT_BLOCKED(30211, "对方不在黑名单中"),
    CONTENT_INVALID(30212, "消息内容需为 1 到 500 个字");

    private final int code;
    private final String msg;

    ChatErrorCode(int code, String msg) {
        this.code = code;
        this.msg = msg;
    }

    @Override
    public int getCode() {
        return code;
    }

    @Override
    public String getMsg() {
        return msg;
    }
}
