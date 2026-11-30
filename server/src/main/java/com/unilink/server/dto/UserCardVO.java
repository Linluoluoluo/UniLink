package com.unilink.server.dto;

import java.util.List;

/** 点头像看到的公开名片：只含同校公开资料，不返回邮箱、真实姓名等身份字段。 */
public record UserCardVO(String userId, String nickname, String avatar, String schoolName, String college,
        String academy, String major, String grade, List<String> skillTags, Integer weeklyHours,
        boolean self, boolean blockedByMe) {
}
