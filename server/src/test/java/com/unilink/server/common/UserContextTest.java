package com.unilink.server.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class UserContextTest {

    @AfterEach
    void cleanUp() {
        UserContext.clear();
    }

    @Test
    void setAndGetRoundTrip() {
        UserContext.set(1L, 2L, "user", "approved");
        assertEquals(1L, UserContext.getUserId());
        assertEquals(2L, UserContext.getSchoolId());
        assertEquals("user", UserContext.getRole());
        assertEquals("approved", UserContext.getAuthStatus());
    }

    @Test
    void requireUserIdThrowsWhenAbsent() {
        assertNull(UserContext.getUserId());
        assertThrows(BizException.class, UserContext::requireUserId);
    }

    @Test
    void requireSchoolIdThrowsWhenUnverified() {
        UserContext.set(1L, null, "user", "none");
        assertThrows(BizException.class, UserContext::requireSchoolId);
    }

    @Test
    void clearRemovesContext() {
        UserContext.set(1L, 2L, "user", "approved");
        UserContext.clear();
        assertNull(UserContext.getUserId());
    }
}
