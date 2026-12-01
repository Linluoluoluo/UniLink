package com.unilink.server.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.unilink.server.common.AuthErrorCode;
import com.unilink.server.common.BizException;
import com.unilink.server.common.ErrorCode;
import com.unilink.server.common.UserContext;
import com.unilink.server.dto.admin.AdminUserDtos.ModerationReq;
import com.unilink.server.entity.School;
import com.unilink.server.entity.User;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.UserModerationMapper;
import com.unilink.server.mapper.UserModerationMapper.AdminUserRow;
import com.unilink.server.mapper.UserModerationMapper.ModerationStatus;
import java.time.LocalDateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UserModerationServiceTest {

    private UserModerationMapper mapper;
    private UserModerationService moderation;
    private AdminUserService admin;

    @BeforeEach
    void setup() {
        mapper = mock(UserModerationMapper.class);
        SchoolMapper schools = mock(SchoolMapper.class);
        when(schools.selectById(1L)).thenReturn(new School());
        moderation = new UserModerationService(mapper);
        admin = new AdminUserService(mapper, schools);
        UserContext.set(100L, null, "admin", "approved");
    }

    @AfterEach
    void clear() {
        UserContext.clear();
    }

    @Test
    void mutedUserCannotSpeakButExpiredMuteIsIgnored() {
        when(mapper.status(7L)).thenReturn(status(null, UserModerationService.now().plusDays(1), "刷屏"));
        BizException muted = assertThrows(BizException.class, () -> moderation.requireCanSpeak(7L));
        assertEquals(AuthErrorCode.ACCOUNT_MUTED.getCode(), muted.getCode());
        assertTrue(muted.getMessage().contains("刷屏"));

        when(mapper.status(8L)).thenReturn(status(null, UserModerationService.now().minusMinutes(1), "过期"));
        assertDoesNotThrow(() -> moderation.requireCanSpeak(8L));
    }

    @Test
    void bannedUserIsRejectedAtLoginWithPermanentLabel() {
        User user = new User();
        user.setBannedUntil(UserModerationService.PERMANENT);
        user.setModerationNote("诈骗");
        BizException banned = assertThrows(BizException.class, () -> UserModerationService.rejectIfBanned(user));
        assertEquals(AuthErrorCode.ACCOUNT_BANNED.getCode(), banned.getCode());
        assertTrue(banned.getMessage().contains("永久"));
        assertTrue(banned.getMessage().contains("诈骗"));
    }

    @Test
    void muteForSevenDaysRequiresReasonAndWritesUntil() {
        when(mapper.user(1L, 7L)).thenReturn(row(7L, "user"));
        assertThrows(BizException.class, () -> admin.mute(7L, new ModerationReq(1L, 7, " ")));
        verify(mapper, never()).mute(anyLong(), anyLong(), any(), any(), any());

        when(mapper.mute(eq(1L), eq(7L), any(), eq("骚扰"), any())).thenReturn(1);
        admin.mute(7L, new ModerationReq(1L, 7, " 骚扰 "));
        verify(mapper).mute(eq(1L), eq(7L), any(LocalDateTime.class), eq("骚扰"), any());
    }

    @Test
    void liftingBanClearsUntilWithoutReason() {
        when(mapper.user(1L, 7L)).thenReturn(row(7L, "user"));
        when(mapper.ban(eq(1L), eq(7L), isNull(), any(), any())).thenReturn(1);
        admin.ban(7L, new ModerationReq(1L, 0, ""));
        verify(mapper).ban(eq(1L), eq(7L), isNull(), any(), any());
    }

    @Test
    void adminAccountsCannotBeModerated() {
        when(mapper.user(1L, 9L)).thenReturn(row(9L, "admin"));
        BizException error = assertThrows(BizException.class, () -> admin.ban(9L, new ModerationReq(1L, -1, "测试")));
        assertEquals(ErrorCode.FORBIDDEN.getCode(), error.getCode());
    }

    @Test
    void deleteRemovesMemberAndRejectsAdminAccount() {
        when(mapper.user(1L, 9L)).thenReturn(row(9L, "admin"));
        BizException forbidden = assertThrows(BizException.class, () -> admin.delete(1L, 9L));
        assertEquals(ErrorCode.FORBIDDEN.getCode(), forbidden.getCode());
        verify(mapper, never()).deleteUser(anyLong(), anyLong());

        when(mapper.user(1L, 7L)).thenReturn(row(7L, "user"));
        when(mapper.deleteUser(1L, 7L)).thenReturn(1);
        admin.delete(1L, 7L);
        verify(mapper).deleteVerificationCodesByUser(7L);
        verify(mapper).deleteVerificationRecords(7L);
        verify(mapper).deleteUser(1L, 7L);
    }

    private static ModerationStatus status(LocalDateTime bannedUntil, LocalDateTime mutedUntil, String note) {
        ModerationStatus status = new ModerationStatus();
        status.setBannedUntil(bannedUntil);
        status.setMutedUntil(mutedUntil);
        status.setModerationNote(note);
        return status;
    }

    private static AdminUserRow row(Long id, String role) {
        AdminUserRow row = new AdminUserRow();
        row.setId(id);
        row.setSchoolId(1L);
        row.setNickname("同学" + id);
        row.setEmail(id + "@a.edu.cn");
        row.setRole(role);
        row.setIdentity("student");
        row.setAuthStatus("approved");
        return row;
    }
}
