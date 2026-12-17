package com.automation.reporting.history;

import com.automation.reporting.report.ReportFormat;
import com.automation.reporting.report.ReportType;
import java.time.LocalDate;
import java.util.Collection;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface StoredReportRepository extends JpaRepository<StoredReport, Long>,
        JpaSpecificationExecutor<StoredReport> {

    static Specification<StoredReport> typeIn(Collection<ReportType> types) {
        return (root, query, cb) -> root.get("type").in(types);
    }

    static Specification<StoredReport> typeIs(ReportType type) {
        return (root, query, cb) -> cb.equal(root.get("type"), type);
    }

    static Specification<StoredReport> formatIs(ReportFormat format) {
        return (root, query, cb) -> cb.equal(root.get("format"), format);
    }

    /** Reports whose period overlaps [from, to]. */
    static Specification<StoredReport> coversAfter(LocalDate from) {
        return (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("periodTo"), from);
    }

    static Specification<StoredReport> coversBefore(LocalDate to) {
        return (root, query, cb) -> cb.lessThanOrEqualTo(root.get("periodFrom"), to);
    }
}
