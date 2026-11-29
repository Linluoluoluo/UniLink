package com.unilink.server.service.info;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.unilink.server.common.*;
import com.unilink.server.dto.info.InfoDtos.*;
import com.unilink.server.entity.School;
import com.unilink.server.entity.info.InfoModels.*;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.info.InfoMapper;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.dao.DuplicateKeyException;

class InfoServiceTest {
    InfoMapper mapper;
    SchoolMapper schools;
    InfoService service;
    LocalDateTime now;
    InfoItem item;

    @BeforeEach
    void setup() {
        mapper = mock(InfoMapper.class);
        schools = mock(SchoolMapper.class);
        Clock clock = Clock.fixed(Instant.parse("2026-11-30T04:00:00Z"), TimeZones.SHANGHAI);
        now = LocalDateTime.now(clock);
        service = new InfoService(mapper, schools, clock);
        UserContext.set(2L, 1L, "user", "approved");
        item = new InfoItem();
        item.setId(7L); item.setSchoolId(1L); item.setCategory("lecture"); item.setSource("计算机科学与技术学院");
        item.setTitle("AI 讲座"); item.setPinned(false); item.setHidden(false); item.setFavoriteCount(0);
        item.setPublishedAt(now);
        when(mapper.item(1L, 7L)).thenReturn(item);
        when(schools.selectById(1L)).thenReturn(new School());
    }

    @AfterEach void clear() { UserContext.clear(); }

    @Test void listIsScopedToOwnSchoolAndMarksFavorites() {
        when(mapper.items(1L, "lecture", null, null, false, 0, 20)).thenReturn(List.of(item));
        when(mapper.count(1L, "lecture", null, null, false)).thenReturn(1L);
        when(mapper.favoritedIds(eq(1L), eq(2L), any())).thenReturn(List.of(7L));
        PageVO<InfoItemVO> page = service.list("lecture", "", false, 1, 20);
        assertEquals(1, page.total());
        assertTrue(page.items().get(0).favorited());
        verify(mapper).items(1L, "lecture", null, null, false, 0, 20);
    }

    @Test void unknownCategoryRejected() {
        assertEquals(40000, assertThrows(BizException.class, () -> service.list("gossip", null, false, 1, 20)).getCode());
    }

    @Test void unverifiedUserCannotRead() {
        UserContext.set(2L, 1L, "user", "pending");
        assertEquals(40300, assertThrows(BizException.class, () -> service.list(null, null, false, 1, 20)).getCode());
    }

    @Test void hiddenItemIsNotFound() {
        item.setHidden(true);
        assertEquals(40400, assertThrows(BizException.class, () -> service.detail(7L)).getCode());
    }

    @Test void favoriteIsIdempotent() {
        when(mapper.favoritedIds(eq(1L), eq(2L), any())).thenReturn(List.of());
        doThrow(new DuplicateKeyException("dup")).when(mapper).insertFavorite(anyLong(), eq(1L), eq(7L), eq(2L), any());
        service.favorite(7L);
        verify(mapper, never()).addFavoriteCount(anyLong(), anyLong(), anyInt(), any());

        when(mapper.favoritedIds(eq(1L), eq(2L), any())).thenReturn(List.of(7L));
        service.favorite(7L);
        verify(mapper, times(1)).insertFavorite(anyLong(), eq(1L), eq(7L), eq(2L), any());
    }

    @Test void alumniMomentsUseReunionsInsteadOfBuddies() {
        when(mapper.identity(1L, 2L)).thenReturn("alumni");
        MomentRow reunion = new MomentRow();
        reunion.setId(9L); reunion.setType("reunion"); reunion.setTitle("十年回校"); reunion.setTime(now.plusDays(3));
        reunion.setJoinedCount(3); reunion.setCapacity(20); reunion.setLocationText("南门");
        when(mapper.activeReunions(eq(1L), eq(now), anyInt())).thenReturn(List.of(reunion));
        List<MomentVO> moments = service.moments();
        assertEquals("reunion", moments.get(0).kind());
        assertTrue(moments.get(0).subtitle().contains("3/20"));
        verify(mapper, never()).recruitingBuddies(anyLong(), any(), anyInt());
    }

    @Test void onlyAdminCanManage() {
        SaveReq req = new SaveReq(1L, "job", "就业指导中心", "双选会", null, "", null, null, true, false);
        assertEquals(40300, assertThrows(BizException.class, () -> service.adminCreate(req)).getCode());
        UserContext.set(1L, null, "admin", "approved");
        InfoItemVO created = service.adminCreate(req);
        assertTrue(created.pinned());
        assertNull(created.link());
        verify(mapper).insert(any(InfoItem.class));
    }
}
