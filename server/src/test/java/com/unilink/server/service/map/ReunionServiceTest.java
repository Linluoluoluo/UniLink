package com.unilink.server.service.map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.unilink.server.common.*;
import com.unilink.server.dto.map.MapDtos.*;
import com.unilink.server.entity.buddy.BuddyModels.Post;
import com.unilink.server.entity.map.MapModels.Member;
import com.unilink.server.entity.map.MapModels.Profile;
import com.unilink.server.mapper.map.MapMapper;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;

class ReunionServiceTest {
    MapMapper mapper;
    ReunionService service;
    Post post;
    LocalDateTime now;

    @BeforeEach
    void setup() {
        mapper = mock(MapMapper.class);
        Clock clock = Clock.fixed(Instant.parse("2026-10-03T04:00:00Z"), TimeZones.SHANGHAI);
        now = LocalDateTime.now(clock);
        service = new ReunionService(mapper, clock);
        post = new Post(); post.setId(10L); post.setSchoolId(1L); post.setAuthorId(1L);
        post.setType("reunion"); post.setTitle("母校十年聚会"); post.setActivityTime(now.plusDays(5));
        post.setLocationText("南门"); post.setCapacity(4); post.setJoinedCount(2); post.setStatus("recruiting");
        post.setHidden(false); post.setAllowStudent(false);
        when(mapper.lockReunion(1L, 10L)).thenReturn(post);
        when(mapper.reunion(1L, 10L)).thenReturn(post);
        when(mapper.profile(eq(1L), anyLong())).thenAnswer(call -> profile(call.getArgument(1), "alumni"));
        when(mapper.members(1L, 10L)).thenReturn(new ArrayList<>(List.of(member(1L), member(2L))));
        doAnswer(call -> { Post p = call.getArgument(0); p.setId(10L); return 1; }).when(mapper).insert(any(Post.class));
    }
    private Profile profile(Long id, String identity) {
        Profile p = new Profile(); p.setId(id); p.setSchoolId(1L); p.setNickname("校友" + id);
        p.setIdentity(identity); p.setAuthStatus("approved"); return p;
    }
    private Member member(Long id) { Member m = new Member(); m.setUserId(id); m.setNickname("校友" + id); return m; }
    private ReunionCreateReq createReq() {
        return new ReunionCreateReq("母校十年聚会", "一起回来看看", now.plusDays(5), "南门", 4, false);
    }
    @AfterEach void clear() { UserContext.clear(); }

    @Test void alumniCanCreate() {
        UserContext.set(1L, 1L, "user", "approved");
        ReunionPostVO vo = service.create(createReq());
        assertEquals("recruiting", vo.status());
        assertEquals(1, vo.joinedCount());
        assertTrue(vo.organizer());
    }
    @Test void studentCannotCreate() {
        UserContext.set(3L, 1L, "user", "approved");
        when(mapper.profile(1L, 3L)).thenReturn(profile(3L, "student"));
        assertEquals(30103, assertThrows(BizException.class, () -> service.create(createReq())).getCode());
    }
    @Test void unverifiedCannotCreate() {
        UserContext.set(3L, 1L, "user", "pending");
        assertEquals(40300, assertThrows(BizException.class, () -> service.create(createReq())).getCode());
    }
    @Test void pastActivityTimeRejected() {
        UserContext.set(1L, 1L, "user", "approved");
        assertEquals(40000, assertThrows(BizException.class,
                () -> service.create(new ReunionCreateReq("晚局", "", now.minusHours(1), "南门", 4, false))).getCode());
    }
    @Test void studentCannotJoinClosedReunion() {
        UserContext.set(3L, 1L, "user", "approved");
        when(mapper.profile(1L, 3L)).thenReturn(profile(3L, "student"));
        assertEquals(30104, assertThrows(BizException.class, () -> service.join(10L)).getCode());
        verify(mapper, never()).addMember(anyLong(), anyLong(), anyLong(), anyLong(), any());
    }
    @Test void studentCanJoinOpenReunion() {
        UserContext.set(3L, 1L, "user", "approved");
        when(mapper.profile(1L, 3L)).thenReturn(profile(3L, "student"));
        post.setAllowStudent(true);
        ReunionPostVO vo = service.join(10L);
        assertEquals(3, vo.joinedCount());
    }
    @Test void alumniCanJoin() {
        UserContext.set(3L, 1L, "user", "approved");
        ReunionPostVO vo = service.join(10L);
        assertEquals(3, vo.joinedCount());
    }
    @Test void fullReunionRejectsNewMember() {
        UserContext.set(3L, 1L, "user", "approved");
        post.setJoinedCount(4); post.setStatus("full");
        assertEquals(30105, assertThrows(BizException.class, () -> service.join(10L)).getCode());
    }
    @Test void joinFillsLastSeat() {
        UserContext.set(3L, 1L, "user", "approved");
        post.setJoinedCount(3);
        assertEquals("recruiting", service.join(10L).status());
    }
    @Test void startedReunionCannotBeJoined() {
        UserContext.set(3L, 1L, "user", "approved");
        post.setActivityTime(now.minusMinutes(1));
        assertEquals(30106, assertThrows(BizException.class, () -> service.join(10L)).getCode());
    }
    @Test void organizerCannotLeave() {
        UserContext.set(1L, 1L, "user", "approved");
        assertEquals(30107, assertThrows(BizException.class, () -> service.leave(10L)).getCode());
    }
    @Test void memberCanLeaveAndReopens() {
        UserContext.set(2L, 1L, "user", "approved");
        post.setJoinedCount(4); post.setStatus("full");
        when(mapper.removeMember(1L, 10L, 2L)).thenReturn(1);
        ReunionPostVO vo = service.leave(10L);
        assertEquals(3, vo.joinedCount()); assertEquals("recruiting", vo.status());
    }
    @Test void hiddenReunionIsInvisible() {
        UserContext.set(1L, 1L, "user", "approved");
        post.setHidden(true);
        assertEquals(30101, assertThrows(BizException.class, () -> service.detail(10L)).getCode());
    }
    @Test void crossSchoolReunionIsNotFound() {
        UserContext.set(1L, 2L, "user", "approved");
        assertEquals(30101, assertThrows(BizException.class, () -> service.detail(10L)).getCode());
    }
}
