package com.unilink.server.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class RTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void okCarriesDataAndSuccessCode() {
        R<String> r = R.ok("hello");
        assertEquals(0, r.getCode());
        assertEquals("成功", r.getMsg());
        assertEquals("hello", r.getData());
    }

    @Test
    void failCarriesErrorCodeAndMsg() {
        R<Void> r = R.fail(ErrorCode.UNAUTHORIZED);
        assertEquals(40100, r.getCode());
        assertEquals("请先登录", r.getMsg());
        assertNull(r.getData());
    }

    @Test
    void dataIsOmittedInJsonWhenNull() throws Exception {
        String json = objectMapper.writeValueAsString(R.fail(ErrorCode.BAD_REQUEST));
        assertFalse(json.contains("data"));
        assertTrue(json.contains("\"code\":40000"));
        assertTrue(json.contains("\"msg\""));
    }
}
