package com.unilink.server.service.map;

import com.unilink.server.entity.buddy.BuddyModels.Post;
import com.unilink.server.mapper.map.MapMapper;
import com.unilink.server.service.buddy.LifecycleStep;
import com.unilink.server.service.chat.ChatNotifier;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MapLifecycle implements LifecycleStep {
    private final MapMapper mapper;
    private final ChatNotifier notifier;
    public MapLifecycle(MapMapper mapper, ChatNotifier notifier) {
        this.mapper = mapper;
        this.notifier = notifier;
    }
    @Override
    @Transactional
    public void scan(Long schoolId, LocalDateTime now) {
        List<Post> due = mapper.unlockDueCapsules(schoolId, now);
        for (Post post : due) {
            notifier.notifyUser(post.getAuthorId(), "capsule-unlock",
                    Map.of("id", post.getId().toString(), "title", post.getTitle()));
        }
        if (!due.isEmpty()) { mapper.markCapsulesVisible(schoolId, now); }
    }
}
