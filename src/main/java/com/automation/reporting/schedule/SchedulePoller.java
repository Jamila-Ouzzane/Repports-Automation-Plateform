package com.automation.reporting.schedule;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Checks every minute for schedules that are due. The next sending time is stored, so a sending
 * missed while the application was stopped is done once at the next start.
 */
@Component
@ConditionalOnProperty(name = "app.schedules.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulePoller {

    private static final Logger log = LoggerFactory.getLogger(SchedulePoller.class);

    private final ScheduleService scheduleService;

    public SchedulePoller(ScheduleService scheduleService) {
        this.scheduleService = scheduleService;
    }

    @Scheduled(initialDelayString = "PT20S", fixedDelayString = "${app.schedules.poll-interval:PT1M}")
    public void poll() {
        try {
            scheduleService.runDue();
        } catch (RuntimeException e) {
            log.error("Scheduled sendings could not be checked", e);
        }
    }
}
