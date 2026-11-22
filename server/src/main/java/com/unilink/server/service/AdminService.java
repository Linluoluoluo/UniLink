package com.unilink.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.unilink.server.common.AuthErrorCode;
import com.unilink.server.common.BizException;
import com.unilink.server.common.ErrorCode;
import com.unilink.server.dto.ReviewReq;
import com.unilink.server.dto.VerificationVO;
import com.unilink.server.entity.School;
import com.unilink.server.entity.User;
import com.unilink.server.entity.VerificationRecord;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.UserMapper;
import com.unilink.server.mapper.VerificationRecordMapper;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminService {

    private final VerificationRecordMapper verificationRecordMapper;
    private final UserMapper userMapper;
    private final SchoolMapper schoolMapper;
    @org.springframework.beans.factory.annotation.Autowired private com.unilink.server.service.activity.ActivityService workflows;

    public AdminService(VerificationRecordMapper verificationRecordMapper, UserMapper userMapper,
            SchoolMapper schoolMapper) {
        this.verificationRecordMapper = verificationRecordMapper;
        this.userMapper = userMapper;
        this.schoolMapper = schoolMapper;
    }

    public List<VerificationVO> listByStatus(String status) {
        return verificationRecordMapper
                .selectList(new LambdaQueryWrapper<VerificationRecord>()
                        .eq(VerificationRecord::getStatus, status)
                        .orderByDesc(VerificationRecord::getId))
                .stream().map(this::toVO).toList();
    }

    @Transactional
    public VerificationVO review(Long reviewerId, Long recordId, ReviewReq req) {
        VerificationRecord record = verificationRecordMapper.selectById(recordId);
        if (record == null) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        if (!"pending".equals(record.getStatus())) {
            throw new BizException(AuthErrorCode.REVIEWED);
        }
        User user = userMapper.selectById(record.getUserId());
        if (user == null) {
            throw new BizException(AuthErrorCode.USER_NOT_FOUND);
        }
        String previousStatus=record.getStatus();
        record.setReviewerId(reviewerId);
        if (Boolean.TRUE.equals(req.getApproved())) {
            if (req.getSchoolId() == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "审核通过必须指定学校");
            }
            if (schoolMapper.selectById(req.getSchoolId()) == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "学校不存在");
            }
            record.setStatus("approved");
            record.setSchoolId(req.getSchoolId());
            user.setSchoolId(req.getSchoolId());
            user.setAuthStatus("approved");
            user.setAuthType("manual");
        } else {
            record.setStatus("rejected");
            user.setAuthStatus("rejected");
        }
        userMapper.updateById(user);
        verificationRecordMapper.updateById(record);
        workflows.audit(user.getSchoolId()==null?0L:user.getSchoolId(),"verification",recordId,Boolean.TRUE.equals(req.getApproved())?"人工审核通过":"人工审核拒绝",previousStatus,record.getStatus());
        return toVO(record);
    }

    private VerificationVO toVO(VerificationRecord record) {
        VerificationVO vo = new VerificationVO();
        vo.setId(record.getId());
        vo.setUserId(record.getUserId());
        vo.setType(record.getType());
        vo.setStatus(record.getStatus());
        vo.setContent(record.getContent());
        vo.setSchoolId(record.getSchoolId());
        vo.setReviewerId(record.getReviewerId());
        vo.setCreatedAt(record.getCreatedAt());
        User user = userMapper.selectById(record.getUserId());
        if (user != null) {
            vo.setNickname(user.getNickname());
            vo.setRealName(user.getRealName());
        }
        if (record.getSchoolId() != null) {
            School school = schoolMapper.selectById(record.getSchoolId());
            vo.setSchoolName(school == null ? null : school.getName());
        }
        return vo;
    }
}
