package com.unilink.server.common;

public enum AuthErrorCode implements BizError {

    CODE_INVALID(40101, "验证码错误或已过期"),
    CODE_TOO_FREQUENT(40102, "发送过于频繁，请稍后再试"),
    EMAIL_UNREGISTERED(40103, "该邮箱未注册"),
    EMAIL_TAKEN(40104, "该邮箱已被使用"),
    DOMAIN_NOT_ALLOWED(40105, "该邮箱域名不在校园白名单内"),
    PHOTO_TOO_LARGE(40107, "学生证照片过大"),
    ALREADY_APPROVED(40106, "已完成身份认证"),
    REVIEWED(40108, "该认证记录已审核"),
    PASSWORD_NOT_SET(40109, "该账号尚未设置密码，请先使用验证码登录"),
    PASSWORD_WRONG(40110, "邮箱或密码错误"),
    PASSWORD_INVALID(40111, "密码长度需为 6 至 64 位"),
    ADMIN_REQUIRED(40301, "需要管理员权限"),
    NOT_APPROVED(40302, "请先完成身份认证"),
    ACCOUNT_BANNED(40303, "账号已被封禁"),
    ACCOUNT_MUTED(40304, "你已被禁言"),
    USER_NOT_FOUND(40401, "用户不存在");

    private final int code;
    private final String msg;

    AuthErrorCode(int code, String msg) {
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
