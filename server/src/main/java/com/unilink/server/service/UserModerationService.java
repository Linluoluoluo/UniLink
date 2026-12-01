package com.unilink.server.service;

import com.unilink.server.common.AuthErrorCode;
import com.unilink.server.common.BizException;
import com.unilink.server.common.TimeZones;
import com.unilink.server.entity.User;
import com.unilink.server.mapper.UserModerationMapper;
import com.unilink.server.mapper.UserModerationMapper.ModerationStatus;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import org.springframework.stereotype.Service;

/**
 * 成员禁言与封号的判定。封号：不能登录、所有接口与私聊连接都被拒绝；
 * 禁言：仍可浏览，但不能发私聊消息、树洞帖与评论、同伴邀约和组队帖。
 */
@Service
public class UserModerationService {

    public static final LocalDateTime PERMANENT = LocalDateTime.of(9999, 12, 31, 23, 59, 59);
    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final UserModerationMapper mapper;

    public UserModerationService(UserModerationMapper mapper) {
        this.mapper = mapper;
    }

    public static LocalDateTime now() {
        return LocalDateTime.now(TimeZones.SHANGHAI);
    }

    public static boolean active(LocalDateTime until, LocalDateTime now) {
        return until != null && until.isAfter(now);
    }

    /** 「永久」或「至 2026-12-08 14:00」。 */
    public static String describe(LocalDateTime until) {
        return PERMANENT.equals(until) ? "永久" : "至 " + until.format(DISPLAY);
    }

    public static String bannedMessage(LocalDateTime until, String note) {
        return "账号已被封禁（" + describe(until) + "）" + reasonSuffix(note);
    }

    public static String mutedMessage(LocalDateTime until, String note) {
        return "你已被禁言（" + describe(until) + "），期间不能发消息或发布内容" + reasonSuffix(note);
    }

    /** 登录签发 token 前、AuthInterceptor 加载用户后调用，封号期间不发 token、不放行接口。 */
    public static void rejectIfBanned(User user) {
        if (active(user.getBannedUntil(), now())) {
            throw new BizException(AuthErrorCode.ACCOUNT_BANNED, bannedMessage(user.getBannedUntil(), user.getModerationNote()));
        }
    }

    /** 私聊长连接等不经过 AuthInterceptor 的入口使用。 */
    public void requireNotBanned(long userId) {
        ModerationStatus status = mapper.status(userId);
        if (status != null && active(status.getBannedUntil(), now())) {
            throw new BizException(AuthErrorCode.ACCOUNT_BANNED, bannedMessage(status.getBannedUntil(), status.getModerationNote()));
        }
    }

    /** 发私聊消息、发帖、评论前调用。 */
    public void requireCanSpeak(long userId) {
        ModerationStatus status = mapper.status(userId);
        if (status == null) {
            return;
        }
        LocalDateTime now = now();
        if (active(status.getBannedUntil(), now)) {
            throw new BizException(AuthErrorCode.ACCOUNT_BANNED, bannedMessage(status.getBannedUntil(), status.getModerationNote()));
        }
        if (active(status.getMutedUntil(), now)) {
            throw new BizException(AuthErrorCode.ACCOUNT_MUTED, mutedMessage(status.getMutedUntil(), status.getModerationNote()));
        }
    }

    private static String reasonSuffix(String note) {
        return note == null || note.isBlank() ? "" : "，原因：" + note;
    }
}
