package com.unilink.server.treehole;

import com.unilink.server.common.BizError;

public enum TreeholeErrorCode implements BizError {

    POST_NOT_FOUND(30901, "帖子不存在或已下架"),
    REPORT_NOT_FOUND(30902, "举报不存在"),
    REPORT_HANDLED(30903, "该举报已处理"),
    REPORT_DUPLICATE(30904, "你已举报过该帖子，请等待处理"),
    UNKNOWN_ACTION(30905, "未知处理方式");

    private final int code;
    private final String msg;

    TreeholeErrorCode(int code, String msg) {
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
