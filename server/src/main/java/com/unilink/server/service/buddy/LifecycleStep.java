package com.unilink.server.service.buddy;

import java.time.LocalDateTime;

/** Modules with timed phases (buddy lifecycle, team invitations) register here instead of adding another scheduler. */
public interface LifecycleStep {
    void scan(Long schoolId, LocalDateTime now);
}
