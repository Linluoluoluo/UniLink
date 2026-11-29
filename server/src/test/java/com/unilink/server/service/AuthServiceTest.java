package com.unilink.server.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

import com.unilink.server.common.AuthErrorCode;
import com.unilink.server.common.BizException;
import com.unilink.server.common.TimeZones;
import com.unilink.server.common.TokenUtil;
import com.unilink.server.dto.EmailVerifyReq;
import com.unilink.server.dto.DemoMailboxVO;
import com.unilink.server.dto.LoginReq;
import com.unilink.server.dto.LoginVO;
import com.unilink.server.dto.ManualVerifyReq;
import com.unilink.server.dto.PasswordLoginReq;
import com.unilink.server.dto.RegisterReq;
import com.unilink.server.dto.ResetPasswordReq;
import com.unilink.server.dto.UserVO;
import com.unilink.server.entity.School;
import com.unilink.server.entity.User;
import com.unilink.server.entity.VerificationCode;
import com.unilink.server.entity.VerificationRecord;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.UserMapper;
import com.unilink.server.mapper.VerificationCodeMapper;
import com.unilink.server.mapper.VerificationRecordMapper;
import java.time.LocalDateTime;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.test.util.ReflectionTestUtils;

class AuthServiceTest {

    private static final String SECRET = "test-secret-0123456789";

    @Mock
    private UserMapper userMapper;

    @Mock
    private SchoolMapper schoolMapper;

    @Mock
    private VerificationCodeMapper verificationCodeMapper;

    @Mock
    private VerificationRecordMapper verificationRecordMapper;

    @Mock
    private UserService userService;

    @Mock
    private ObjectProvider<JavaMailSender> mailSenderProvider;

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private DemoMailboxService demoMailboxService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        authService = new AuthService(userMapper, schoolMapper, verificationCodeMapper,
                verificationRecordMapper, userService, mailSenderProvider, demoMailboxService);
        ReflectionTestUtils.setField(authService, "tokenSecret", SECRET);
        ReflectionTestUtils.setField(authService, "codeTtlSeconds", 300L);
        ReflectionTestUtils.setField(authService, "codeRetrySeconds", 60L);
        ReflectionTestUtils.setField(authService, "devReturnCode", true);
        ReflectionTestUtils.setField(authService,"environment",new org.springframework.mock.env.MockEnvironment().withProperty("spring.profiles.active","test"));
        ((org.springframework.mock.env.MockEnvironment)org.springframework.test.util.ReflectionTestUtils.getField(authService,"environment")).setActiveProfiles("test");
        ReflectionTestUtils.setField(authService, "mailFrom", "noreply@unilink.test");
        when(userService.toUserVO(any())).thenReturn(new UserVO());
    }

    @Test
    void sendCodeRegisterRejectsTakenEmail() {
        when(userMapper.selectCount(any())).thenReturn(1L);
        BizException e = assertThrows(BizException.class, () -> authService.sendCode("a@b.com", "register"));
        assertEquals(AuthErrorCode.EMAIL_TAKEN.getCode(), e.getCode());
    }

    @Test
    void sendCodeLoginRejectsUnknownEmail() {
        when(userMapper.selectCount(any())).thenReturn(0L);
        BizException e = assertThrows(BizException.class, () -> authService.sendCode("a@b.com", "login"));
        assertEquals(AuthErrorCode.EMAIL_UNREGISTERED.getCode(), e.getCode());
    }

    @Test
    void sendCodeVerifyRejectsNonCampusDomain() {
        when(schoolMapper.selectOne(any())).thenReturn(null);
        BizException e = assertThrows(BizException.class, () -> authService.sendCode("a@gmail.com", "verify"));
        assertEquals(AuthErrorCode.DOMAIN_NOT_ALLOWED.getCode(), e.getCode());
    }

    @Test
    void demoModeRequiresManualStudentVerification() {
        when(demoMailboxService.isEnabled()).thenReturn(true);
        BizException e = assertThrows(BizException.class, () -> authService.sendCode("a@b.edu.cn", "verify"));
        assertEquals(40000, e.getCode());
    }

    @Test
    void sendCodeThrottlesWithinRetryWindow() {
        when(userMapper.selectCount(any())).thenReturn(0L);
        VerificationCode recent = new VerificationCode();
        recent.setCreatedAt(LocalDateTime.now(TimeZones.SHANGHAI).minusSeconds(30));
        when(verificationCodeMapper.selectOne(any())).thenReturn(recent);
        BizException e = assertThrows(BizException.class, () -> authService.sendCode("a@b.com", "register"));
        assertEquals(AuthErrorCode.CODE_TOO_FREQUENT.getCode(), e.getCode());
    }

    @Test
    void sendCodeInDevelopmentReturnsCodeWithoutSendingMail() {
        when(userMapper.selectCount(any())).thenReturn(0L);
        String code = authService.sendCode("a@b.com", "register");
        assertTrue(code.matches("\\d{6}"));
        verify(mailSenderProvider, never()).getIfAvailable();
    }

    @Test
    void sendCodeWithSmtpSendsMessageAndHidesCode() {
        ReflectionTestUtils.setField(authService, "devReturnCode", false);
        when(userMapper.selectCount(any())).thenReturn(0L);
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);

        assertEquals(null, authService.sendCode("a@b.com", "register"));

        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(mail.capture());
        assertEquals("noreply@unilink.test", mail.getValue().getFrom());
        assertEquals("a@b.com", mail.getValue().getTo()[0]);
        assertTrue(mail.getValue().getText().matches("(?s).*\\d{6}.*"));
    }

    @Test
    void allocatedMailboxSendsCodeToItsOwnMailpit() {
        ReflectionTestUtils.setField(authService, "devReturnCode", false);
        DemoMailboxVO mailbox = new DemoMailboxVO("demo1@unilink.test", "http://100.1.2.3:8026",
                "mailbox", "secret");
        when(demoMailboxService.allocate()).thenReturn(mailbox);
        when(demoMailboxService.sendIfAssigned(any(), any())).thenReturn(true);

        var result = authService.allocateDemoMailboxAndSendCode();

        assertEquals(mailbox, result.demoMailbox());
        assertEquals(null, result.devCode());
        verify(demoMailboxService).requireAssigned(mailbox.email());
        verify(demoMailboxService).sendIfAssigned(any(), any());
        verify(mailSenderProvider, never()).getIfAvailable();
    }

    @Test
    void sendCodeWithoutSmtpFailsInsteadOfClaimingDelivery() {
        ReflectionTestUtils.setField(authService, "devReturnCode", false);
        when(userMapper.selectCount(any())).thenReturn(0L);
        assertThrows(BizException.class, () -> authService.sendCode("a@b.com", "register"));
    }

    @Test
    void registerWithValidCodeCreatesUserAndToken() {
        when(userMapper.selectCount(any())).thenReturn(0L);
        when(verificationCodeMapper.selectOne(any())).thenReturn(null);
        String devCode = authService.sendCode("a@b.com", "register");
        assertNotNull(devCode);
        assertTrue(devCode.matches("\\d{6}"));

        when(verificationCodeMapper.selectOne(any()))
                .thenReturn(codeRecord("a@b.com", "register", devCode, 0, future()));
        when(userMapper.insert(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(9L);
            return 1;
        });

        RegisterReq req = new RegisterReq();
        req.setEmail("a@b.com");
        req.setCode(devCode);
        req.setNickname("小明");
        req.setRealName("张三");
        LoginVO vo = authService.register(req);

        assertNotNull(vo.getToken());
        assertEquals(9L, TokenUtil.parseUserId(vo.getToken(), SECRET));
        verify(verificationCodeMapper).updateById(any(VerificationCode.class));
    }

    @Test
    void loginRejectsWrongCode() {
        when(verificationCodeMapper.selectOne(any()))
                .thenReturn(codeRecord("a@b.com", "login", "000000", 0, future()));
        LoginReq req = new LoginReq();
        req.setEmail("a@b.com");
        req.setCode("111111");
        BizException e = assertThrows(BizException.class, () -> authService.login(req));
        assertEquals(AuthErrorCode.CODE_INVALID.getCode(), e.getCode());
    }

    @Test
    void loginRejectsExpiredCode() {
        when(verificationCodeMapper.selectOne(any()))
                .thenReturn(codeRecord("a@b.com", "login", "000000", 0, past()));
        LoginReq req = new LoginReq();
        req.setEmail("a@b.com");
        req.setCode("000000");
        BizException e = assertThrows(BizException.class, () -> authService.login(req));
        assertEquals(AuthErrorCode.CODE_INVALID.getCode(), e.getCode());
    }

    @Test
    void loginRejectsUsedCode() {
        when(verificationCodeMapper.selectOne(any()))
                .thenReturn(codeRecord("a@b.com", "login", "000000", 1, future()));
        LoginReq req = new LoginReq();
        req.setEmail("a@b.com");
        req.setCode("000000");
        BizException e = assertThrows(BizException.class, () -> authService.login(req));
        assertEquals(AuthErrorCode.CODE_INVALID.getCode(), e.getCode());
    }

    @Test
    void emailVerifyBindsSchoolAndApproves() {
        User user = new User();
        user.setId(1L);
        user.setEmail("a@gmail.com");
        user.setAuthStatus("none");
        when(userMapper.selectById(1L)).thenReturn(user);
        School school = new School();
        school.setId(2L);
        school.setEmailDomain("b.edu.cn");
        when(schoolMapper.selectOne(any())).thenReturn(school);
        when(userMapper.selectCount(any())).thenReturn(0L);
        when(verificationCodeMapper.selectOne(any()))
                .thenReturn(codeRecord("x@b.edu.cn", "verify", "123456", 0, future()));

        EmailVerifyReq req = new EmailVerifyReq();
        req.setEmail("x@b.edu.cn");
        req.setCode("123456");
        authService.emailVerify(1L, req);

        assertEquals("approved", user.getAuthStatus());
        assertEquals(2L, user.getSchoolId());
        assertEquals("email", user.getAuthType());
        assertEquals("x@b.edu.cn", user.getVerifiedEmail());
        verify(userMapper).updateById(user);
    }

    @Test
    void emailVerifyRejectsAlreadyApproved() {
        User user = new User();
        user.setId(1L);
        user.setAuthStatus("approved");
        when(userMapper.selectById(1L)).thenReturn(user);

        EmailVerifyReq req = new EmailVerifyReq();
        req.setEmail("x@b.edu.cn");
        req.setCode("123456");
        BizException e = assertThrows(BizException.class, () -> authService.emailVerify(1L, req));
        assertEquals(AuthErrorCode.ALREADY_APPROVED.getCode(), e.getCode());
    }

    @Test
    void manualVerifyCreatesPendingRecord() {
        User user = new User();
        user.setId(1L);
        user.setAuthStatus("none");
        when(userMapper.selectById(1L)).thenReturn(user);

        ManualVerifyReq req = new ManualVerifyReq();
        req.setPhoto("aGk=");
        req.setRealName("李四");
        authService.manualVerify(1L, req);

        ArgumentCaptor<VerificationRecord> captor = ArgumentCaptor.forClass(VerificationRecord.class);
        verify(verificationRecordMapper).insert(captor.capture());
        assertEquals("pending", captor.getValue().getStatus());
        assertEquals("manual", captor.getValue().getType());
        assertEquals("aGk=", captor.getValue().getContent());
        assertEquals("pending", user.getAuthStatus());
        assertEquals("李四", user.getRealName());
        verify(userMapper).updateById(user);
    }

    @Test
    void registerWithoutNicknameGeneratesPlaceholderAndPasswordLoginSucceeds() {
        when(userMapper.selectCount(any())).thenReturn(0L);
        when(verificationCodeMapper.selectOne(any()))
                .thenReturn(codeRecord("u@b.com", "register", "654321", 0, future()));
        final User[] saved = new User[1];
        when(userMapper.insert(any(User.class))).thenAnswer(invocation -> {
            User u = invocation.getArgument(0);
            u.setId(42L);
            saved[0] = u;
            return 1;
        });

        RegisterReq reg = new RegisterReq();
        reg.setEmail("u@b.com");
        reg.setCode("654321");
        reg.setPassword("secret123");
        authService.register(reg);

        assertNotNull(saved[0]);
        assertTrue(saved[0].getNickname().startsWith("新同学_"));
        assertEquals(Boolean.FALSE, saved[0].getProfileInitialized());
        assertNotNull(saved[0].getPasswordHash());

        when(userMapper.selectOne(any())).thenReturn(saved[0]);
        PasswordLoginReq loginReq = new PasswordLoginReq();
        loginReq.setEmail("u@b.com");
        loginReq.setPassword("secret123");
        LoginVO loginVO = authService.loginByPassword(loginReq);
        assertEquals(42L, TokenUtil.parseUserId(loginVO.getToken(), SECRET));

        loginReq.setPassword("wrong999");
        BizException wrong = assertThrows(BizException.class, () -> authService.loginByPassword(loginReq));
        assertEquals(AuthErrorCode.PASSWORD_WRONG.getCode(), wrong.getCode());
    }

    @Test
    void resetPasswordByCodeUpdatesHashAndLogsIn() {
        User user = new User();
        user.setId(77L);
        user.setEmail("u@b.com");
        when(userMapper.selectOne(any())).thenReturn(user);
        when(verificationCodeMapper.selectOne(any()))
                .thenReturn(codeRecord("u@b.com", "login", "888888", 0, future()));

        ResetPasswordReq req = new ResetPasswordReq();
        req.setEmail("u@b.com");
        req.setCode("888888");
        req.setNewPassword("newpass888");
        LoginVO vo = authService.resetPasswordByCode(req);

        assertEquals(77L, TokenUtil.parseUserId(vo.getToken(), SECRET));
        assertTrue(com.unilink.server.common.PasswordUtil.matches("newpass888", user.getPasswordHash()));
        verify(userMapper).updateById(user);
    }

    private VerificationCode codeRecord(String email, String scene, String code, int used, LocalDateTime expiresAt) {
        VerificationCode record = new VerificationCode();
        record.setEmail(email);
        record.setScene(scene);
        record.setCode(code);
        record.setUsed(used);
        record.setExpiresAt(expiresAt);
        record.setCreatedAt(LocalDateTime.now(TimeZones.SHANGHAI));
        return record;
    }

    private LocalDateTime future() {
        return LocalDateTime.now(TimeZones.SHANGHAI).plusMinutes(5);
    }

    private LocalDateTime past() {
        return LocalDateTime.now(TimeZones.SHANGHAI).minusMinutes(5);
    }
}
