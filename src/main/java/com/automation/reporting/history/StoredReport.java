package com.automation.reporting.history;

import com.automation.reporting.report.ReportFormat;
import com.automation.reporting.report.ReportType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * A generated report kept in the history. The file itself is on disk
 * ({@code app.reports.storage-dir}); this row has its description.
 */
@Entity
@Table(name = "stored_report", indexes = @Index(name = "idx_stored_report_generated_at", columnList = "generatedAt"))
public class StoredReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReportType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ReportFormat format;

    @Column(nullable = false)
    private LocalDate periodFrom;

    @Column(nullable = false)
    private LocalDate periodTo;

    /** Name given to the downloaded file. */
    @Column(nullable = false)
    private String filename;

    /** Path of the file, relative to the storage folder. */
    @Column(nullable = false, unique = true)
    private String storagePath;

    private long sizeBytes;

    @Column(nullable = false)
    private Instant generatedAt;

    /** Username, or "système" for scheduled reports. */
    @Column(nullable = false, length = 50)
    private String generatedBy;

    /** Name printed on the report. */
    @Column(nullable = false, length = 100)
    private String generatedByName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReportOrigin origin;

    protected StoredReport() {
    }

    StoredReport(ReportType type, ReportFormat format, LocalDate periodFrom, LocalDate periodTo, String filename,
                 String storagePath, long sizeBytes, Instant generatedAt, String generatedBy,
                 String generatedByName, ReportOrigin origin) {
        this.type = type;
        this.format = format;
        this.periodFrom = periodFrom;
        this.periodTo = periodTo;
        this.filename = filename;
        this.storagePath = storagePath;
        this.sizeBytes = sizeBytes;
        this.generatedAt = generatedAt;
        this.generatedBy = generatedBy;
        this.generatedByName = generatedByName;
        this.origin = origin;
    }

    public Long getId() {
        return id;
    }

    public ReportType getType() {
        return type;
    }

    public ReportFormat getFormat() {
        return format;
    }

    public LocalDate getPeriodFrom() {
        return periodFrom;
    }

    public LocalDate getPeriodTo() {
        return periodTo;
    }

    public String getFilename() {
        return filename;
    }

    public String getStoragePath() {
        return storagePath;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public Instant getGeneratedAt() {
        return generatedAt;
    }

    public LocalDateTime getGeneratedAtLocal() {
        return LocalDateTime.ofInstant(generatedAt, ZoneId.systemDefault());
    }

    public String getGeneratedBy() {
        return generatedBy;
    }

    public String getGeneratedByName() {
        return generatedByName;
    }

    public ReportOrigin getOrigin() {
        return origin;
    }
}
