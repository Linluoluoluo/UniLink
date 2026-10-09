package com.unilink.server.chat;

import com.unilink.server.common.BizError;

public enum ChatErrorCode implements BizError {

    SELF(30201, "不能对自己操作"),
    PEER_NOT_FOUND(30202, "对方不在本校或未完成认证"),
    ALREADY_FRIENDS(30203, "你们已经是好友"),
    REQUEST_PENDING(30204, "已发送过好友申请，请等待对方处理"),
    INCOMING_PENDING(30205, "对方已向你发起申请，请在收到的申请中处理"),
    REQUEST_CLOSED(30206, "好友申请不存在或已处理"),
    BLOCKED(30207, "已被拉黑，无法发送消息"),
    RATE_LIMIT(30208, "对方回复前，24 小时内仅能发送一条"),
    CONVERSATION_NOT_FOUND(30209, "会话不存在"),
    NOT_FRIEND(30210, "你们还不是好友"),
    NOT_BLOCKED(30211, "对方不在黑名单中"),
    CONTENT_INVALID(30212, "消息内容需为 1 到 500 个字"),
    TOPIC_INVALID(30213, "这条破冰话题已经不能发送");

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
