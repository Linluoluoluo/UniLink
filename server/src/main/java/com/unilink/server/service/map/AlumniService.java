package com.unilink.server.service.map;

import com.unilink.server.common.*;
import com.unilink.server.dto.map.MapDtos.*;
import com.unilink.server.entity.map.MapModels.AlumniUser;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.map.MapMapper;
import java.time.*;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class AlumniService {
    private final MapMapper mapper;
    private final SchoolMapper schools;
    private final Clock clock;

    @Autowired
    public AlumniService(MapMapper mapper, SchoolMapper schools) {
        this(mapper, schools, Clock.system(TimeZones.SHANGHAI));
    }

    AlumniService(MapMapper mapper, SchoolMapper schools, Clock clock) {
        this.mapper = mapper;
        this.schools = schools;
        this.clock = clock;
    }

    private LocalDateTime now() { return LocalDateTime.now(clock); }

    private void adminSchool(Long schoolId) {
        if (!"admin".equals(UserContext.getRole())) { throw new BizException(ErrorCode.FORBIDDEN); }
        if (schoolId == null || schools.selectById(schoolId) == null) { throw new BizException(ErrorCode.BAD_REQUEST, "请选择有效学校"); }
    }

    private void page(int page, int size) {
        if (page < 1 || page > 10000 || size < 1 || size > 50) {
            throw new BizException(ErrorCode.BAD_REQUEST, "page 需为 1..10000，pageSize 需为 1..50");
        }
    }

    public PageVO<AlumniUserVO> users(Long schoolId, int page, int size) {
        adminSchool(schoolId); page(page, size);
        List<AlumniUserVO> items = mapper.users(schoolId, (page - 1) * size, size).stream()
                .map(this::toVO).toList();
        return new PageVO<>(items, mapper.userCount(schoolId), page, size);
    }

    public AlumniUserVO updateIdentity(Long id, IdentityReq req) {
        adminSchool(req.schoolId());
        if (req.graduationYear() != null && (req.graduationYear() < 1950 || req.graduationYear() > 2100)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "毕业年份需为 1950..2100");
        }
        AlumniUser user = mapper.user(req.schoolId(), id);
        if (user == null) { throw new BizException(ErrorCode.NOT_FOUND, "本校用户不存在"); }
        mapper.updateIdentity(req.schoolId(), id, req.identity(), req.graduationYear(), now());
        user.setIdentity(req.identity()); user.setGraduationYear(req.graduationYear());
        return toVO(user);
    }

    public GraduateResult graduate(GraduateReq req) {
        adminSchool(req.schoolId());
        if (req.year() < 1950 || req.year() > 2100) {
            throw new BizException(ErrorCode.BAD_REQUEST, "毕业年份需为 1950..2100");
        }
        return new GraduateResult(mapper.graduate(req.schoolId(), req.year(), now()));
    }

    private AlumniUserVO toVO(AlumniUser u) {
        return new AlumniUserVO(u.getId().toString(), u.getNickname(), u.getRealName(), u.getEmail(),
                u.getIdentity(), u.getGraduationYear(), u.getAuthStatus());
    }
}
