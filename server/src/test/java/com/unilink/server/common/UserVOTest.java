package com.unilink.server.common;

import static org.junit.jupiter.api.Assertions.assertFalse;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unilink.server.dto.UserVO;
import org.junit.jupiter.api.Test;

class UserVOTest {

    @Test
    void serializedUserVOMustNotExposeRealName() throws Exception {
        UserVO vo = new UserVO();
        vo.setId(1L);
        vo.setNickname("小明");
        String json = new ObjectMapper().writeValueAsString(vo);
        assertFalse(json.toLowerCase().contains("realname"));
        assertFalse(json.toLowerCase().contains("passwordhash"));
        assertFalse(json.contains("张三"));
    }
}
