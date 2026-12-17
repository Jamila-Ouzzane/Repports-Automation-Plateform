package com.automation.reporting.schedule;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ReportScheduleRepository extends JpaRepository<ReportSchedule, Long> {

    List<ReportSchedule> findAllByOrderByNameAsc();

    @Query("select s.id from ReportSchedule s where s.enabled = true and s.nextRunAt <= :now order by s.nextRunAt")
    List<Long> findDueIds(Instant now);
}
