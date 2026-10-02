package com.unilink.server.service;

import com.unilink.server.common.AuthErrorCode;
import com.unilink.server.common.BizException;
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
        if (user.getSchoolId() != null) {
            School school = schoolMapper.selectById(user.getSchoolId());
            vo.setSchoolName(school == null ? null : school.getName());
        }
        return vo;
    }

    public UserVO updateNickname(Long userId, String nickname) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(AuthErrorCode.USER_NOT_FOUND);
        }
        user.setNickname(nickname);
        userMapper.updateById(user);
        return toUserVO(user);
    }
}
