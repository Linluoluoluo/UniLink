package com.unilink.server.group;

import com.unilink.server.common.BizError;

public enum GroupErrorCode implements BizError {

    NAME(30601, "群名称需为 1 到 40 个字"),
    LIMIT(30602, "群人数不能超过 50 人"),
    NOT_MEMBER(30603, "你不在这个群里"),
    NOT_FOUND(30604, "群不存在"),
    NOT_OWNER(30605, "只有群主可以解散群"),
    DISBANDED(30606, "群已解散"),
    BUDDY(30607, "只能为你参加的搭子局建群"),
    PEER(30608, "对方不在本校或未完成认证"),
    OWNER_LEAVE(30609, "群主不能退出，请改为解散群"),
    CONTENT(30610, "消息内容需为 1 到 500 个字");

    private final int code;
    private final String msg;

    GroupErrorCode(int code, String msg) {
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
