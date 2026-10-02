package com.unilink.server.common;

public final class UserContext {

    private static final ThreadLocal<Ctx> CTX = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(Long userId, Long schoolId, String role, String authStatus) {
        CTX.set(new Ctx(userId, schoolId, role, authStatus));
    }

    public static Long getUserId() {
        Ctx ctx = CTX.get();
        return ctx == null ? null : ctx.userId();
    }

    public static Long getSchoolId() {
        Ctx ctx = CTX.get();
        return ctx == null ? null : ctx.schoolId();
    }

    public static String getRole() {
        Ctx ctx = CTX.get();
        return ctx == null ? null : ctx.role();
    }

    public static String getAuthStatus() {
        Ctx ctx = CTX.get();
        return ctx == null ? null : ctx.authStatus();
    }

    public static Long requireUserId() {
        Long userId = getUserId();
        if (userId == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return userId;
    }

    public static Long requireSchoolId() {
        Long schoolId = getSchoolId();
        if (schoolId == null) {
            throw new BizException(AuthErrorCode.NOT_APPROVED);
        }
        return schoolId;
    }

    public static void clear() {
        CTX.remove();
    }

    private record Ctx(Long userId, Long schoolId, String role, String authStatus) {
    }
}
