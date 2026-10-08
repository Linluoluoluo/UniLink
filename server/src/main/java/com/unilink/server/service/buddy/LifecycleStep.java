package com.unilink.server.service.buddy;

import java.time.LocalDateTime;

/** Future map/capsule/group modules register phases here instead of adding another scheduler. */
public interface LifecycleStep {
    void scan(Long schoolId, LocalDateTime now);
}
