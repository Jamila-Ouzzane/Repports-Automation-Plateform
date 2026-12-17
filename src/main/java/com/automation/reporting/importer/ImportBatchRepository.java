package com.automation.reporting.importer;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ImportBatchRepository extends JpaRepository<ImportBatch, Long> {

    List<ImportBatch> findTop50ByOrderByUploadedAtDesc();

    @Query("select b from ImportBatch b left join fetch b.issues where b.id = :id")
    Optional<ImportBatch> findWithIssues(long id);
}
