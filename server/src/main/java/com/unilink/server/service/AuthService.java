package com.unilink.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.unilink.server.common.AuthErrorCode;
import com.unilink.server.common.BizException;
import com.unilink.server.common.ErrorCode;
import com.unilink.server.common.PasswordUtil;
import com.unilink.server.common.TimeZones;
import com.unilink.server.common.TokenUtil;
import com.unilink.server.dto.EmailVerifyReq;
import com.unilink.server.dto.DemoMailboxCodeVO;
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
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserMapper userMapper;
    private final SchoolMapper schoolMapper;
    private final VerificationCodeMapper verificationCodeMapper;
    private final VerificationRecordMapper verificationRecordMapper;
    private final UserService userService;
    private final DemoMailboxService demoMailboxService;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    @Value("${auth.token-secret}")
    private String tokenSecret;

    @Value("${auth.code-ttl-seconds:300}")
    private long codeTtlSeconds;

    @Value("${auth.code-retry-seconds:60}")
    private long codeRetrySeconds;

    @Value("${auth.dev-return-code:false}")
    private boolean devReturnCode;

    @org.springframework.beans.factory.annotation.Autowired private org.springframework.core.env.Environment environment;

    @Value("${APP_MAIL_FROM:${spring.mail.username:}}")
    private String mailFrom;

    public AuthService(UserMapper userMapper, SchoolMapper schoolMapper,
            VerificationCodeMapper verificationCodeMapper,
            VerificationRecordMapper verificationRecordMapper,
            UserService userService, ObjectProvider<JavaMailSender> mailSenderProvider,
            DemoMailboxService demoMailboxService) {
        this.userMapper = userMapper;
        this.schoolMapper = schoolMapper;
        this.verificationCodeMapper = verificationCodeMapper;
        this.verificationRecordMapper = verificationRecordMapper;
        this.userService = userService;
        this.mailSenderProvider = mailSenderProvider;
        this.demoMailboxService = demoMailboxService;
    }

    @Transactional
    public DemoMailboxCodeVO allocateDemoMailboxAndSendCode() {
        DemoMailboxVO mailbox = demoMailboxService.allocate();
        String devCode = sendCode(mailbox.email(), "register");
        return new DemoMailboxCodeVO(mailbox, devCode);
    }

    @Transactional
    public String sendCode(String email, String scene) {
        switch (scene) {
            case "register" -> {
                demoMailboxService.requireAssigned(email);
                if (userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getEmail, email)) > 0) {
                    throw new BizException(AuthErrorCode.EMAIL_TAKEN);
                }
            }
            case "login" -> {
                if (userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getEmail, email)) == 0) {
                    throw new BizException(AuthErrorCode.EMAIL_UNREGISTERED);
                }
            }
            case "verify" -> {
                if (demoMailboxService.isEnabled()) {
                    throw new BizException(ErrorCode.BAD_REQUEST,
                            "演示模式请使用学生证人工认证");
                }
                if (findSchoolByEmail(email) == null) {
                    throw new BizException(AuthErrorCode.DOMAIN_NOT_ALLOWED);
                }
            }
            default -> throw new BizException(AuthErrorCode.CODE_INVALID);
        }
        VerificationCode latest = latestCode(email, scene);
        if (latest != null) {
            long elapsed = Duration.between(latest.getCreatedAt(), LocalDateTime.now(TimeZones.SHANGHAI)).toSeconds();
            if (elapsed < codeRetrySeconds) {
                long waitSec = Math.max(1L, codeRetrySeconds - Math.max(0L, elapsed));
                throw new BizException(AuthErrorCode.CODE_TOO_FREQUENT.getCode(),
                        "发送过于频繁，请 " + waitSec + " 秒后重试");
            }
        }
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        VerificationCode entity = new VerificationCode();
        entity.setEmail(email);
        entity.setScene(scene);
        entity.setCode(code);
        entity.setUsed(0);
        entity.setExpiresAt(LocalDateTime.now(TimeZones.SHANGHAI).plusSeconds(codeTtlSeconds));
        if(devReturnCode && java.util.Arrays.stream(environment.getActiveProfiles()).noneMatch(p -> java.util.Set.of("local","dev","test").contains(p))) throw new BizException(ErrorCode.BAD_REQUEST,"验证码回显仅限显式开发环境");
        verificationCodeMapper.insert(entity);
        if (devReturnCode) {
            return code;
        }
        if (mailFrom == null || mailFrom.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST,"邮件服务未配置，请联系管理员或使用学生证认证");
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailFrom);
        message.setTo(email);
        message.setSubject("UniLink 验证码");
        message.setText("您的 UniLink 验证码是 " + code + "，有效期 " + (codeTtlSeconds / 60) + " 分钟。请勿转发给他人。");
        try {
        if (!demoMailboxService.sendIfAssigned(email, message)) {
            JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
            if (mailSender == null) {
                throw new BizException(ErrorCode.BAD_REQUEST,"邮件服务暂不可用，请稍后重试或使用学生证认证");
            }
            mailSender.send(message);
        }
        } catch (org.springframework.mail.MailException exception) {
            log.warn("Verification code mail failed for scene={}", scene, exception);
            throw new BizException(ErrorCode.BAD_REQUEST,"验证码邮件发送失败，请稍后重试或使用学生证认证");
        }
        return null;
    }

    public LoginVO register(RegisterReq req) {
        demoMailboxService.requireAssigned(req.getEmail());
        verifyCode(req.getEmail(), "register", req.getCode());
        if (userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getEmail, req.getEmail())) > 0) {
            throw new BizException(AuthErrorCode.EMAIL_TAKEN);
        }
        User user = new User();
        user.setEmail(req.getEmail());
        boolean hasCustomNickname = req.getNickname() != null && !req.getNickname().isBlank();
        if (hasCustomNickname) {
            user.setNickname(req.getNickname().trim());
            user.setProfileInitialized(true);
        } else {
            String suffix = String.format("%04d", RANDOM.nextInt(10_000));
            user.setNickname("新同学_" + suffix);
            user.setProfileInitialized(false);
        }
        user.setRealName(req.getRealName() == null ? "" : req.getRealName().trim());
        user.setIdentity("student");
        user.setAuthStatus("none");
        user.setRole("user");
        if (req.getPassword() != null && !req.getPassword().isBlank()) {
            if (req.getPassword().length() < 6 || req.getPassword().length() > 64) {
                throw new BizException(AuthErrorCode.PASSWORD_INVALID);
            }
            user.setPasswordHash(PasswordUtil.hash(req.getPassword()));
        }
        userMapper.insert(user);
        return buildLoginVO(user);
    }

    public LoginVO login(LoginReq req) {
        verifyCode(req.getEmail(), "login", req.getCode());
        User user = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getEmail, req.getEmail()));
        if (user == null) {
            throw new BizException(AuthErrorCode.EMAIL_UNREGISTERED);
        }
        return buildLoginVO(user);
    }

    public LoginVO loginByPassword(PasswordLoginReq req) {
        User user = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getEmail, req.getEmail()));
        if (user == null) {
            throw new BizException(AuthErrorCode.EMAIL_UNREGISTERED);
        }
        if (user.getPasswordHash() == null || user.getPasswordHash().isBlank()) {
            throw new BizException(AuthErrorCode.PASSWORD_NOT_SET);
        }
        if (!PasswordUtil.matches(req.getPassword(), user.getPasswordHash())) {
            throw new BizException(AuthErrorCode.PASSWORD_WRONG);
        }
        return buildLoginVO(user);
    }

    public LoginVO resetPasswordByCode(ResetPasswordReq req) {
        User user = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getEmail, req.getEmail()));
        if (user == null) {
            throw new BizException(AuthErrorCode.EMAIL_UNREGISTERED);
        }
        verifyCode(req.getEmail(), "login", req.getCode());
        user.setPasswordHash(PasswordUtil.hash(req.getNewPassword()));
        userMapper.updateById(user);
        return buildLoginVO(user);
    }

    public UserVO emailVerify(Long userId, EmailVerifyReq req) {
        if (demoMailboxService.isEnabled()) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "演示模式请使用学生证人工认证");
        }
        User user = requireUser(userId);
        if ("approved".equals(user.getAuthStatus())) {
            throw new BizException(AuthErrorCode.ALREADY_APPROVED);
        }
        School school = findSchoolByEmail(req.getEmail());
        if (school == null) {
            throw new BizException(AuthErrorCode.DOMAIN_NOT_ALLOWED);
        }
        if (userMapper.selectCount(new LambdaQueryWrapper<User>()
                .and(w -> w.eq(User::getEmail, req.getEmail()).or().eq(User::getVerifiedEmail, req.getEmail()))
                .ne(User::getId, userId)) > 0) {
            throw new BizException(AuthErrorCode.EMAIL_TAKEN);
        }
        verifyCode(req.getEmail(), "verify", req.getCode());
        user.setSchoolId(school.getId());
        user.setVerifiedEmail(req.getEmail());
        user.setAuthStatus("approved");
        user.setAuthType("email");
        userMapper.updateById(user);
        return userService.toUserVO(user);
    }

    public UserVO manualVerify(Long userId, ManualVerifyReq req) {
        User user = requireUser(userId);
        if ("approved".equals(user.getAuthStatus())) {
            throw new BizException(AuthErrorCode.ALREADY_APPROVED);
        }
        if (req.getRealName() != null && !req.getRealName().isBlank()) {
            user.setRealName(req.getRealName().trim());
        }
        VerificationRecord record = new VerificationRecord();
        record.setUserId(userId);
        record.setType("manual");
        record.setStatus("pending");
        record.setContent(req.getPhoto());
        verificationRecordMapper.insert(record);
        user.setAuthStatus("pending");
        userMapper.updateById(user);
        return userService.toUserVO(user);
    }

    public UserVO me(Long userId) {
        return userService.toUserVO(requireUser(userId));
    }

    private void verifyCode(String email, String scene, String code) {
        VerificationCode latest = latestCode(email, scene);
        if (latest == null
                || latest.getUsed() == 1
                || !latest.getCode().equals(code)
                || latest.getExpiresAt().isBefore(LocalDateTime.now(TimeZones.SHANGHAI))) {
            throw new BizException(AuthErrorCode.CODE_INVALID);
        }
        latest.setUsed(1);
        verificationCodeMapper.updateById(latest);
    }

    private VerificationCode latestCode(String email, String scene) {
        return verificationCodeMapper.selectOne(new LambdaQueryWrapper<VerificationCode>()
                .eq(VerificationCode::getEmail, email)
                .eq(VerificationCode::getScene, scene)
                .orderByDesc(VerificationCode::getId)
                .last("LIMIT 1"));
    }

    private School findSchoolByEmail(String email) {
        String domain = email.substring(email.indexOf('@') + 1).toLowerCase();
        return schoolMapper.selectOne(new LambdaQueryWrapper<School>().eq(School::getEmailDomain, domain));
    }

    private User requireUser(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(AuthErrorCode.USER_NOT_FOUND);
        }
        return user;
    }

    private LoginVO buildLoginVO(User user) {
        UserModerationService.rejectIfBanned(user);
        LoginVO vo = new LoginVO();
        vo.setToken(TokenUtil.generate(user.getId(), tokenSecret));
        vo.setUser(userService.toUserVO(user));
        return vo;
    }
}
