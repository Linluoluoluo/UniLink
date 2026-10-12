package com.unilink.server.service.map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.unilink.server.common.*;
import com.unilink.server.dto.map.MapDtos.*;
import com.unilink.server.entity.School;
import com.unilink.server.entity.map.MapModels.AlumniUser;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.map.MapMapper;
import java.time.*;
import org.junit.jupiter.api.*;

class AlumniServiceTest {
    MapMapper mapper;
    SchoolMapper schools;
    AlumniService service;

    @BeforeEach
    void setup() {
        mapper = mock(MapMapper.class);
        schools = mock(SchoolMapper.class);
        service = new AlumniService(mapper, schools,
                Clock.fixed(Instant.parse("2026-10-03T04:00:00Z"), TimeZones.SHANGHAI));
        when(schools.selectById(1L)).thenReturn(new School());
        UserContext.set(100L, 1L, "admin", "approved");
    }
    private AlumniUser user() {
        AlumniUser u = new AlumniUser(); u.setId(5L); u.setNickname("小明"); u.setRealName("王小明");
        u.setEmail("a@b.com"); u.setIdentity("student"); u.setGraduationYear(2027); u.setAuthStatus("approved");
        return u;
    }
    @AfterEach void clear() { UserContext.clear(); }

    @Test void nonAdminIsForbidden() {
        UserContext.set(100L, 1L, "user", "approved");
        assertEquals(40300, assertThrows(BizException.class, () -> service.users(1L, 1, 20)).getCode());
    }
    @Test void unknownSchoolRejected() {
        assertEquals(40000, assertThrows(BizException.class, () -> service.users(9L, 1, 20)).getCode());
    }
    @Test void singleIdentitySwitchUpdatesUser() {
        when(mapper.user(1L, 5L)).thenReturn(user());
        AlumniUserVO vo = service.updateIdentity(5L, new IdentityReq(1L, "alumni", 2027));
        assertEquals("alumni", vo.identity());
        verify(mapper).updateIdentity(eq(1L), eq(5L), eq("alumni"), eq(2027), any());
    }
    @Test void identitySwitchRequiresExistingUser() {
        assertEquals(40400, assertThrows(BizException.class,
                () -> service.updateIdentity(9L, new IdentityReq(1L, "alumni", null))).getCode());
    }
    @Test void yearOutOfRangeRejected() {
        assertEquals(40000, assertThrows(BizException.class,
                () -> service.updateIdentity(5L, new IdentityReq(1L, "alumni", 1800))).getCode());
        assertEquals(40000, assertThrows(BizException.class,
                () -> service.graduate(new GraduateReq(1L, 3000))).getCode());
    }
    @Test void graduateReturnsAffectedCount() {
        when(mapper.graduate(eq(1L), eq(2026), any())).thenReturn(3);
        assertEquals(3, service.graduate(new GraduateReq(1L, 2026)).updated());
        verify(mapper).graduate(eq(1L), eq(2026), any());
    }
    @Test void usersPageMapsRows() {
        when(mapper.users(1L, 0, 20)).thenReturn(java.util.List.of(user()));
        when(mapper.userCount(1L)).thenReturn(1L);
        PageVO<AlumniUserVO> page = service.users(1L, 1, 20);
        assertEquals(1, page.total());
        assertEquals("王小明", page.items().get(0).realName());
    }
}
