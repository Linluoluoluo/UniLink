package com.unilink.server.team;

import com.unilink.server.common.BizError;

public enum TeamErrorCode implements BizError {

    NAME(31001, "队伍名称需为 1 到 40 个字"),
    INTRO(31002, "队伍介绍最多 500 字"),
    GAPS(31003, "请至少设置一个结构化缺口"),
    TAG_NAME(31004, "技能标签需为 1 到 16 个字"),
    TAG_EXISTS(31005, "该技能标签已存在"),
    TAGS_REQUIRED(31006, "请选择或输入技能标签"),
    NOT_FOUND(31007, "队伍不存在或已下架"),
    CLOSED(31008, "队伍已补满，停止招募"),
    DUPLICATE(31009, "你已申请过该队伍"),
    ALREADY_MEMBER(31010, "你已经在队伍中"),
    OWNER_LEAVE(31011, "队长不能退出，可联系管理员处理"),
    NOT_MEMBER(31012, "你不在这个队伍里"),
    NOT_OWNER(31013, "只有队长可以操作"),
    DECIDED(31014, "该申请已处理或不存在"),
    UNKNOWN_TAG(31015, "技能标签不存在或不属于本校"),
    UNKNOWN_COMPETITION(31016, "赛事不存在或不属于本校"),
    PROFILE(31017, "请先在个人资料中完善技能标签与目标赛事"),
    COMPETITION_EXISTS(31018, "该校已存在同名赛事");

    private final int code;
    private final String msg;

    TeamErrorCode(int code, String msg) {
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
