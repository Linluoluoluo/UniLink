package com.unilink.server.service;

import com.unilink.server.common.AuthErrorCode;
import com.unilink.server.common.BizException;
import com.unilink.server.common.PasswordUtil;
import com.unilink.server.dto.UpdatePasswordReq;
import com.unilink.server.dto.UpdateProfileReq;
import com.unilink.server.dto.UserVO;
import com.unilink.server.entity.School;
import com.unilink.server.entity.User;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.UserMapper;
import org.springframework.stereotype.Service;

@Service
public class UserService {

    private final UserMapper userMapper;
    private final SchoolMapper schoolMapper;

    public UserService(UserMapper userMapper, SchoolMapper schoolMapper) {
        this.userMapper = userMapper;
        this.schoolMapper = schoolMapper;
    }

    public UserVO toUserVO(User user) {
        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setNickname(user.getNickname());
        vo.setEmail(user.getEmail());
        vo.setVerifiedEmail(user.getVerifiedEmail());
        vo.setIdentity(user.getIdentity());
        vo.setAuthStatus(user.getAuthStatus());
        vo.setAuthType(user.getAuthType());
        vo.setSchoolId(user.getSchoolId());
        vo.setRole(user.getRole());
        vo.setCollege(user.getCollege());
        vo.setAcademy(user.getAcademy());
        vo.setMajor(user.getMajor());
        vo.setGrade(user.getGrade());
        vo.setAvatar(user.getAvatar());
        vo.setHasPassword(user.getPasswordHash() != null && !user.getPasswordHash().isBlank());
        vo.setProfileInitialized(user.getProfileInitialized() == null || Boolean.TRUE.equals(user.getProfileInitialized()));
        if (user.getSchoolId() != null) {
            School school = schoolMapper.selectById(user.getSchoolId());
            vo.setSchoolName(school == null ? null : school.getName());
        }
        return vo;
    }

    public UserVO updateNickname(Long userId, String nickname) {
        User user = requireUser(userId);
        user.setNickname(nickname.trim());
        user.setProfileInitialized(true);
        userMapper.updateById(user);
        return toUserVO(user);
    }

    public UserVO updateProfile(Long userId, UpdateProfileReq req) {
        User user = requireUser(userId);
        user.setNickname(req.getNickname().trim());
        user.setProfileInitialized(true);
        if (req.getAvatar() != null) {
            user.setAvatar(cleanNullable(req.getAvatar()));
        }
        user.setCollege(cleanNullable(req.getCollege()));
        user.setAcademy(cleanNullable(req.getAcademy()));
        user.setMajor(cleanNullable(req.getMajor()));
        user.setGrade(cleanNullable(req.getGrade()));
        userMapper.updateById(user);
        return toUserVO(user);
    }

    public UserVO updatePassword(Long userId, UpdatePasswordReq req) {
        User user = requireUser(userId);
        String next = req.getNewPassword();
        if (next == null || next.length() < 6 || next.length() > 64) {
            throw new BizException(AuthErrorCode.PASSWORD_INVALID);
        }
        boolean alreadyHas = user.getPasswordHash() != null && !user.getPasswordHash().isBlank();
        if (alreadyHas && (req.getOldPassword() == null || !PasswordUtil.matches(req.getOldPassword(), user.getPasswordHash()))) {
            throw new BizException(AuthErrorCode.PASSWORD_WRONG.getCode(), "原密码不正确");
        }
        user.setPasswordHash(PasswordUtil.hash(next));
        userMapper.updateById(user);
        return toUserVO(user);
    }

    private User requireUser(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(AuthErrorCode.USER_NOT_FOUND);
        }
        return user;
    }

    private String cleanNullable(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
