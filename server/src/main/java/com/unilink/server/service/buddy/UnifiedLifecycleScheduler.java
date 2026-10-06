package com.unilink.server.service.buddy;

import com.unilink.server.common.TimeZones;
import com.unilink.server.entity.School;
import com.unilink.server.mapper.SchoolMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class UnifiedLifecycleScheduler {
    private final SchoolMapper schools;
    private final List<LifecycleStep> steps;
    public UnifiedLifecycleScheduler(SchoolMapper schools,List<LifecycleStep> steps) {
        this.schools=schools; this.steps=steps;
    }
    @Scheduled(fixedDelayString="${posts.scan-delay-ms:60000}",initialDelayString="${posts.scan-initial-delay-ms:1000}")
    public void scan() {
        LocalDateTime now=LocalDateTime.now(TimeZones.SHANGHAI);
        for (School school : schools.selectList(null)) {
            for (LifecycleStep step : steps) { step.scan(school.getId(),now); }
        }
    }
}
