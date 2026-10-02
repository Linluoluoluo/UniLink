package com.unilink.server.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class TokenUtilTest {

    private static final String SECRET = "test-secret-0123456789";

    @Test
    void generateThenParseReturnsUserId() {
        String token = TokenUtil.generate(123L, SECRET);
        assertEquals(123L, TokenUtil.parseUserId(token, SECRET));
    }

    @Test
    void expiredTokenIsRejected() {
        String token = TokenUtil.generate(123L, SECRET, -10);
        assertNull(TokenUtil.parseUserId(token, SECRET));
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = TokenUtil.generate(123L, SECRET);
        String tampered = token.substring(0, token.length() - 2) + "xx";
        assertNull(TokenUtil.parseUserId(tampered, SECRET));
    }

    @Test
    void wrongSecretIsRejected() {
        String token = TokenUtil.generate(123L, SECRET);
        assertNull(TokenUtil.parseUserId(token, "another-secret"));
    }

    @Test
    void garbageTokenIsRejected() {
        assertNull(TokenUtil.parseUserId("not.a.token", SECRET));
        assertNull(TokenUtil.parseUserId("", SECRET));
        assertNull(TokenUtil.parseUserId(null, SECRET));
    }
}
