package com.unilink.server.service.buddy;

import com.unilink.server.mapper.buddy.BuddyMapper;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BuddyLifecycle implements LifecycleStep {
    private final BuddyMapper mapper;
    public BuddyLifecycle(BuddyMapper mapper) {
        this.mapper=mapper;
    }
    @Override
    @Transactional
    public void scan(Long schoolId,LocalDateTime now) {
        mapper.startActivities(schoolId,now);
        mapper.expireActivities(schoolId,now);
        mapper.fadePosts(schoolId,now);
    }
}
