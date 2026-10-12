package com.unilink.server.map;

import com.unilink.server.common.BizError;

public enum MapErrorCode implements BizError {

    POST_NOT_FOUND(30101, "帖子不存在或胶囊未解锁"),
    CAPSULE_DATE_INVALID(30102, "解锁日期必须是未来时间"),
    ALUMNI_ONLY(30103, "仅校友可发起回校局"),
    STUDENT_NOT_ALLOWED(30104, "该回校局未开放给在校生"),
    REUNION_FULL(30105, "人数已满"),
    REUNION_CLOSED(30106, "活动已开始或已结束"),
    ORGANIZER_CANNOT_LEAVE(30107, "发起人不能退出自己发起的回校局"),
    TOO_MANY_IMAGES(30108, "最多上传 3 张图片"),
    TOO_MANY_TAGS(30109, "最多选择 5 个标签");

    private final int code;
    private final String msg;

    MapErrorCode(int code, String msg) {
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
