package com.unilink.server.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unilink.server.common.BizException;
import com.unilink.server.common.ErrorCode;
import com.unilink.server.common.UserContext;
import com.unilink.server.dto.UserCardVO;
import com.unilink.server.entity.School;
import com.unilink.server.entity.User;
import com.unilink.server.entity.team.TeamModels.Profile;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.UserMapper;
import com.unilink.server.mapper.chat.ChatMapper;
import com.unilink.server.mapper.team.TeamMapper;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;

@Service
public class UserCardService {

    private final UserMapper users;
    private final SchoolMapper schools;
    private final TeamMapper teams;
    private final ChatMapper chat;
    private final ObjectMapper json;

    public UserCardService(UserMapper users, SchoolMapper schools, TeamMapper teams, ChatMapper chat, ObjectMapper json) {
        this.users = users;
        this.schools = schools;
        this.teams = teams;
        this.chat = chat;
        this.json = json;
    }

    public UserCardVO card(Long targetId) {
        long viewerId = UserContext.requireUserId();
        if (!"approved".equals(UserContext.getAuthStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "请先完成校园认证");
        }
        long schoolId = UserContext.requireSchoolId();
        User user = targetId == null ? null : users.selectById(targetId);
        if (user == null || !Objects.equals(user.getSchoolId(), schoolId) || !"approved".equals(user.getAuthStatus())) {
            throw new BizException(ErrorCode.NOT_FOUND, "对方不在本校或未完成认证");
        }
        School school = schools.selectById(schoolId);
        Profile profile = teams.profile(schoolId, user.getId());
        boolean self = user.getId() == viewerId;
        boolean blockedByMe = !self && chat.findBlock(schoolId, viewerId, user.getId()) != null;
        return new UserCardVO(user.getId().toString(), user.getNickname(), user.getAvatar(),
                school == null ? null : school.getName(), user.getCollege(), user.getAcademy(), user.getMajor(),
                user.getGrade(), profile == null ? List.of() : skillTags(profile.getSkillTags()),
                profile == null ? null : profile.getWeeklyHours(), self, blockedByMe);
    }

    private List<String> skillTags(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        try {
            List<String> tags = json.readValue(raw, new TypeReference<List<String>>() { });
            return tags == null ? List.of() : List.copyOf(tags);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("技能标签数据格式错误", e);
        }
    }
}
