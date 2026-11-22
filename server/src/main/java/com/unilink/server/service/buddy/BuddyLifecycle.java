package com.unilink.server.service.buddy;

import com.unilink.server.mapper.buddy.BuddyMapper;
import java.time.LocalDateTime;
import java.time.YearMonth;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BuddyLifecycle implements LifecycleStep {
    private final BuddyMapper mapper;
    private final int confirmDays;
    public BuddyLifecycle(BuddyMapper mapper,@Value("${punctuality.confirm-days:7}") int confirmDays) {
        this.mapper=mapper; this.confirmDays=confirmDays;
    }
    @Override
    @Transactional
    public void scan(Long schoolId,LocalDateTime now) {
        mapper.startActivities(schoolId,now);
        mapper.expireActivities(schoolId,now);
        mapper.fadePosts(schoolId,now);
        mapper.resetMonth(schoolId,YearMonth.from(now).toString(),now);
        mapper.abandon(schoolId,now.minusDays(confirmDays),now);
    }
}
