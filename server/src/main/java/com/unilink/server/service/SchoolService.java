package com.unilink.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.unilink.server.dto.SchoolVO;
import com.unilink.server.entity.School;
import com.unilink.server.mapper.SchoolMapper;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class SchoolService {

    private final SchoolMapper schoolMapper;

    public SchoolService(SchoolMapper schoolMapper) {
        this.schoolMapper = schoolMapper;
    }

    public List<SchoolVO> list() {
        return schoolMapper.selectList(new LambdaQueryWrapper<School>().orderByAsc(School::getId))
                .stream().map(this::toVO).toList();
    }

    private SchoolVO toVO(School school) {
        SchoolVO vo = new SchoolVO();
        vo.setId(school.getId());
        vo.setName(school.getName());
        vo.setEmailDomain(school.getEmailDomain());
        return vo;
    }
}
