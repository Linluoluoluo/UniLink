package com.unilink.server.service.group;

import com.unilink.server.mapper.group.GroupMapper;
import com.unilink.server.service.buddy.LifecycleStep;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GroupLifecycle implements LifecycleStep {

    private final GroupMapper mapper;

    public GroupLifecycle(GroupMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public void scan(Long schoolId, LocalDateTime now) {
        mapper.dormant(schoolId, now.minusDays(30), now);
    }
}
