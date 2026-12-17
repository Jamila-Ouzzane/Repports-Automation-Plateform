package com.automation.reporting.data;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ProductionEntryRepository extends JpaRepository<ProductionEntry, Long> {

    @Query("select e from ProductionEntry e where e.date between :from and :to order by e.date, e.line, e.shift")
    List<ProductionEntry> findBetween(LocalDate from, LocalDate to);

    @Query("select max(e.date) from ProductionEntry e")
    Optional<LocalDate> findLatestDate();

    @Modifying
    @Query("delete from ProductionEntry e where e.date in :dates")
    int deleteByDates(Collection<LocalDate> dates);
}
