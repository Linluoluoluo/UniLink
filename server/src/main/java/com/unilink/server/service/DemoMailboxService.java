package com.unilink.server.service;

import com.unilink.server.common.BizException;
import com.unilink.server.common.ErrorCode;
import com.unilink.server.common.TimeZones;
import com.unilink.server.dto.DemoMailboxAdminVO;
import com.unilink.server.dto.DemoMailboxVO;
import com.unilink.server.mapper.DemoMailboxMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;

@Service
public class DemoMailboxService {

    private static final int SLOT_COUNT = 4;
    private static final int FIRST_UI_PORT = 8026;
    private static final String DOMAIN = "unilink.test";
    private static final String USERNAME = "mailbox";

    private final DemoMailboxMapper mapper;
    private final Environment environment;

    @Value("${DEMO_MAILPIT_ENABLED:false}")
    private boolean enabled;

    @Value("${TAILSCALE_IP:}")
    private String tailscaleIp;

    public DemoMailboxService(DemoMailboxMapper mapper, Environment environment) {
        this.mapper = mapper;
        this.environment = environment;
    }

    public DemoMailboxVO allocate() {
        requireEnabled();
        if (tailscaleIp == null || tailscaleIp.isBlank()) {
            throw new IllegalStateException("TAILSCALE_IP 未配置");
        }
        for (int slot = 1; slot <= SLOT_COUNT; slot++) {
            String password = passwordFor(slot);
            String email = "demo" + slot + "@" + DOMAIN;
            if (mapper.claim(slot, email, LocalDateTime.now(TimeZones.SHANGHAI)) == 1) {
                return new DemoMailboxVO(email, "http://" + tailscaleIp + ":" + (FIRST_UI_PORT + slot - 1),
                        USERNAME, password);
            }
        }
        throw new BizException(ErrorCode.BAD_REQUEST, "测试邮箱已分配完，请联系管理员");
    }

    public void requireAssigned(String email) {
        if (enabled && mapper.slotForEmail(email) == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请先在注册页领取测试邮箱");
        }
    }

    public boolean sendIfAssigned(String email, SimpleMailMessage message) {
        Integer slot = mapper.slotForEmail(email);
        if (slot == null) {
            return false;
        }
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost("mailpit-" + slot);
        sender.setPort(1025);
        sender.send(message);
        return true;
    }

    public List<DemoMailboxAdminVO> listAssignments() {
        return mapper.listAssignments();
    }

    public boolean isEnabled() {
        return enabled;
    }

    private String passwordFor(int slot) {
        String password = environment.getProperty("DEMO_MAILPIT_PASSWORD_" + slot);
        if (password == null || password.isBlank()) {
            throw new IllegalStateException("DEMO_MAILPIT_PASSWORD_" + slot + " 未配置");
        }
        return password;
    }

    private void requireEnabled() {
        if (!enabled) {
            throw new BizException(ErrorCode.BAD_REQUEST, "测试邮箱未启用");
        }
    }
}
