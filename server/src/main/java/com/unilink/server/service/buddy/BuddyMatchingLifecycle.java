package com.unilink.server.service.buddy;

import java.time.LocalDateTime;
import org.springframework.stereotype.Service;

@Service
public class BuddyMatchingLifecycle implements LifecycleStep {
    private final BuddyMatchingService matching;

    public BuddyMatchingLifecycle(BuddyMatchingService matching) { this.matching = matching; }

    @Override
    public void scan(Long schoolId, LocalDateTime now) { matching.refreshSchool(schoolId); }
}
