package com.unilink.server.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.unilink.server.common.BizException;
import com.unilink.server.mapper.DemoMailboxMapper;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.core.env.Environment;
import org.springframework.test.util.ReflectionTestUtils;

class DemoMailboxServiceTest {

    @Mock
    private DemoMailboxMapper mapper;

    @Mock
    private Environment environment;

    private DemoMailboxService service;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        service = new DemoMailboxService(mapper, environment);
        ReflectionTestUtils.setField(service, "enabled", true);
        ReflectionTestUtils.setField(service, "tailscaleIp", "100.1.2.3");
        for (int slot = 1; slot <= 4; slot++) {
            when(environment.getProperty("DEMO_MAILPIT_PASSWORD_" + slot)).thenReturn("password-" + slot);
        }
    }

    @Test
    void skipsClaimedSlotAndReturnsDistinctInboxCredentials() {
        when(mapper.claim(eq(2), eq("demo2@unilink.test"), any(LocalDateTime.class))).thenReturn(1);

        var result = service.allocate();

        assertEquals("demo2@unilink.test", result.email());
        assertEquals("http://100.1.2.3:8027", result.inboxUrl());
        assertEquals("password-2", result.password());
    }

    @Test
    void rejectsUnallocatedAddressInDemoMode() {
        when(mapper.slotForEmail("someone@example.com")).thenReturn(null);
        assertThrows(BizException.class, () -> service.requireAssigned("someone@example.com"));
    }

    @Test
    void rejectsWhenPoolIsFull() {
        assertThrows(BizException.class, () -> service.allocate());
    }
}
