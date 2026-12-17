package com.automation.reporting.data;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface DefectEntryRepository extends JpaRepository<DefectEntry, Long> {

    @Query("select e from DefectEntry e where e.date between :from and :to order by e.date, e.line, e.shift")
    List<DefectEntry> findBetween(LocalDate from, LocalDate to);

    @Modifying
    @Query("delete from DefectEntry e where e.date in :dates")
    int deleteByDates(Collection<LocalDate> dates);
}
