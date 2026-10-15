package com.unilink.server.service.map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.unilink.server.common.*;
import com.unilink.server.dto.map.MapDtos.*;
import com.unilink.server.entity.buddy.BuddyModels.Post;
import com.unilink.server.entity.map.MapModels.Place;
import com.unilink.server.mapper.map.MapMapper;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;

class MapServiceTest {
    MapMapper mapper;
    MapService service;
    Post post;
    LocalDateTime now;

    @BeforeEach
    void setup() {
        mapper = mock(MapMapper.class);
        Clock clock = Clock.fixed(Instant.parse("2026-10-03T04:00:00Z"), TimeZones.SHANGHAI);
        now = LocalDateTime.now(clock);
        service = new MapService(mapper, clock, 7);
        UserContext.set(2L, 1L, "user", "approved");
        post = new Post(); post.setId(10L); post.setSchoolId(1L); post.setAuthorId(2L);
        post.setType("map"); post.setTitle("图书馆见"); post.setHidden(false);
        post.setVisibilityMode("normal"); post.setStatus("visible"); post.setCreatedAt(now);
        when(mapper.post(1L, 10L)).thenReturn(post);
        doAnswer(call -> { Post p = call.getArgument(0); p.setId(10L); return 1; }).when(mapper).insert(any(Post.class));
    }
    private CreateReq normalReq() {
        return new CreateReq("图书馆见", "一起自习", "normal", null, "图书馆", null,
                new java.math.BigDecimal("116.31"), new java.math.BigDecimal("39.96"), null, null);
    }
    @AfterEach void clear() { UserContext.clear(); }

    private Post createdPost() {
        ArgumentCaptor<Post> cap = ArgumentCaptor.forClass(Post.class);
        verify(mapper).insert(cap.capture());
        return cap.getValue();
    }
    @Test void normalCreateIsVisibleAndFadesInSevenDays() {
        service.create(normalReq());
        Post saved = createdPost();
        assertEquals("visible", saved.getStatus());
        assertEquals(now.plusDays(7), saved.getExpiresAt());
        assertEquals("normal", saved.getVisibilityMode());
        assertNull(saved.getCapsuleVisibleAt());
    }
    @Test void capsuleCreateIsLockedAndFadesAfterUnlock() {
        LocalDateTime unlock = now.plusDays(30);
        MapPostVO vo = service.create(new CreateReq("给未来", "十年后再看", "capsule", unlock, "湖边", null,
                null, null, null, List.of("计算机学院")));
        Post saved = createdPost();
        assertEquals("locked", saved.getStatus());
        assertEquals(unlock.plusDays(7), saved.getExpiresAt());
        assertEquals(unlock, saved.getCapsuleVisibleAt());
        assertEquals(List.of("计算机学院"), vo.tags());
    }
    @Test void capsuleDateInPastRejected() {
        assertEquals(30102, assertThrows(BizException.class,
                () -> service.create(new CreateReq("给未来", "", "capsule", now, "湖边", null, null, null, null, null))).getCode());
    }
    @Test void capsuleDateRequired() {
        assertEquals(30102, assertThrows(BizException.class,
                () -> service.create(new CreateReq("给未来", "", "capsule", null, "湖边", null, null, null, null, null))).getCode());
    }
    @Test void normalPostWithUnlockDateRejected() {
        assertEquals(40000, assertThrows(BizException.class,
                () -> service.create(new CreateReq("普通帖", "", "normal", now.plusDays(1), "湖边", null, null, null, null, null))).getCode());
    }
    @Test void locationRequired() {
        assertEquals(40000, assertThrows(BizException.class,
                () -> service.create(new CreateReq("帖", "", "normal", null, "  ", "  ", null, null, null, null))).getCode());
    }
    @Test void tooManyTagsRejected() {
        List<String> six = List.of("a", "b", "c", "d", "e", "f");
        assertEquals(30109, assertThrows(BizException.class,
                () -> service.create(new CreateReq("帖", "", "normal", null, "湖边", null, null, null, null, six))).getCode());
    }
    @Test void tooManyImagesRejected() {
        assertEquals(30108, assertThrows(BizException.class,
                () -> service.create(new CreateReq("帖", "", "normal", null, "湖边", null, null, null,
                        List.of("i1", "i2", "i3", "i4"), null))).getCode());
    }
    @Test void lockedCapsuleDetailIsInvisible() {
        post.setVisibilityMode("capsule"); post.setCapsuleVisibleAt(now.plusDays(1)); post.setStatus("locked");
        assertEquals(30101, assertThrows(BizException.class, () -> service.detail(10L)).getCode());
    }
    @Test void unlockedCapsuleDetailIsVisible() {
        post.setVisibilityMode("capsule"); post.setCapsuleVisibleAt(now.minusDays(1)); post.setStatus("visible");
        assertEquals("10", service.detail(10L).id());
    }
    @Test void hiddenPostIsInvisible() {
        post.setHidden(true);
        assertEquals(30101, assertThrows(BizException.class, () -> service.detail(10L)).getCode());
    }
    @Test void crossSchoolPostIsNotFound() {
        UserContext.set(2L, 2L, "user", "approved");
        assertEquals(30101, assertThrows(BizException.class, () -> service.detail(10L)).getCode());
    }
    @Test void unverifiedUserCannotPost() {
        UserContext.set(2L, 1L, "user", "pending");
        assertEquals(40300, assertThrows(BizException.class, () -> service.create(normalReq())).getCode());
    }
    @Test void unknownListModeRejected() {
        assertEquals(40000, assertThrows(BizException.class, () -> service.list("mystery", null, 1, 20)).getCode());
    }
    @Test void listPassesCleanTag() {
        when(mapper.posts(eq(1L), eq("all"), eq("计算机学院"), any(), anyInt(), anyInt())).thenReturn(List.of());
        when(mapper.postCount(eq(1L), eq("all"), eq("计算机学院"), any())).thenReturn(0L);
        PageVO<MapPostVO> page = service.list("all", " 计算机学院 ", 1, 20);
        assertEquals(0, page.total());
        verify(mapper).posts(eq(1L), eq("all"), eq("计算机学院"), any(), anyInt(), anyInt());
    }
    @Test void placesAreMappedToVO() {
        Place p = new Place(); p.setId(90000001L); p.setName("图书馆");
        p.setLng(new java.math.BigDecimal("116.31")); p.setLat(new java.math.BigDecimal("39.96"));
        when(mapper.places(1L)).thenReturn(List.of(p));
        assertEquals(List.of(new MapPlaceVO("90000001", "图书馆", p.getLng(), p.getLat())), service.places());
    }
    @Test void emptyTagsFallBackToDefaults() {
        when(mapper.tags(1L)).thenReturn(List.of());
        assertFalse(service.tags().isEmpty());
    }
}
