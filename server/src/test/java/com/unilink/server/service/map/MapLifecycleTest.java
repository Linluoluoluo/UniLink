package com.unilink.server.service.map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.unilink.server.common.TimeZones;
import com.unilink.server.entity.buddy.BuddyModels.Post;
import com.unilink.server.mapper.map.MapMapper;
import com.unilink.server.service.chat.ChatNotifier;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;

class MapLifecycleTest {
    MapMapper mapper;
    ChatNotifier notifier;
    MapLifecycle lifecycle;
    LocalDateTime now;

    @BeforeEach
    void setup() {
        mapper = mock(MapMapper.class);
        notifier = mock(ChatNotifier.class);
        lifecycle = new MapLifecycle(mapper, notifier);
        now = LocalDateTime.now(Clock.fixed(Instant.parse("2026-10-03T04:00:00Z"), TimeZones.SHANGHAI));
    }

    @Test void dueCapsulesUnlockAndNotifyAuthors() {
        Post a = new Post(); a.setId(11L); a.setAuthorId(2L); a.setTitle("给未来");
        Post b = new Post(); b.setId(12L); b.setAuthorId(3L); b.setTitle("你好");
        when(mapper.unlockDueCapsules(1L, now)).thenReturn(List.of(a, b));
        lifecycle.scan(1L, now);
        verify(notifier).notifyUser(2L, "capsule-unlock", Map.of("id", "11", "title", "给未来"));
        verify(notifier).notifyUser(3L, "capsule-unlock", Map.of("id", "12", "title", "你好"));
        verify(mapper).markCapsulesVisible(1L, now);
    }
    @Test void nothingDueMeansNoNotifyNoUpdate() {
        when(mapper.unlockDueCapsules(1L, now)).thenReturn(List.of());
        lifecycle.scan(1L, now);
        verify(notifier, never()).notifyUser(anyLong(), anyString(), any());
        verify(mapper, never()).markCapsulesVisible(anyLong(), any());
    }
}
