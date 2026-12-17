package com.automation.reporting.importer;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** One uploaded file and the result of its processing. */
@Entity
@Table(name = "import_batch")
public class ImportBatch {

    /** Only the first errors are stored; {@link #errorCount} has the real total. */
    public static final int MAX_STORED_ISSUES = 200;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ImportFileType fileType;

    @Column(nullable = false)
    private String filename;

    @Column(nullable = false, length = 50)
    private String uploadedBy;

    @Column(nullable = false)
    private Instant uploadedAt = Instant.now();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ImportStatus status = ImportStatus.EN_COURS;

    private int rowCount;

    private int emptyRows;

    private int errorCount;

    /** Rows of earlier imports replaced by this one (same days). */
    private int replacedRows;

    private LocalDate periodFrom;

    private LocalDate periodTo;

    @ElementCollection
    @CollectionTable(name = "import_issue", joinColumns = @JoinColumn(name = "batch_id"))
    @OrderColumn(name = "position")
    private List<ImportIssue> issues = new ArrayList<>();

    protected ImportBatch() {
    }

    public ImportBatch(ImportFileType fileType, String filename, String uploadedBy) {
        this.fileType = fileType;
        this.filename = filename;
        this.uploadedBy = uploadedBy;
    }

    void reject(List<ImportIssue> errors, int emptyRows) {
        this.status = ImportStatus.REJETE;
        this.errorCount = errors.size();
        this.emptyRows = emptyRows;
        this.issues.clear();
        this.issues.addAll(errors.subList(0, Math.min(errors.size(), MAX_STORED_ISSUES)));
    }

    void accept(int rowCount, int emptyRows, int replacedRows, LocalDate periodFrom, LocalDate periodTo) {
        this.status = ImportStatus.VALIDE;
        this.rowCount = rowCount;
        this.emptyRows = emptyRows;
        this.replacedRows = replacedRows;
        this.periodFrom = periodFrom;
        this.periodTo = periodTo;
    }

    public Long getId() {
        return id;
    }

    public ImportFileType getFileType() {
        return fileType;
    }

    public String getFilename() {
        return filename;
    }

    public String getUploadedBy() {
        return uploadedBy;
    }

    public Instant getUploadedAt() {
        return uploadedAt;
    }

    /** Upload time in the server's time zone, for display. */
    public LocalDateTime getUploadedAtLocal() {
        return LocalDateTime.ofInstant(uploadedAt, ZoneId.systemDefault());
    }

    public ImportStatus getStatus() {
        return status;
    }

    public int getRowCount() {
        return rowCount;
    }

    public int getEmptyRows() {
        return emptyRows;
    }

    public int getErrorCount() {
        return errorCount;
    }

    public int getReplacedRows() {
        return replacedRows;
    }

    public LocalDate getPeriodFrom() {
        return periodFrom;
    }

    public LocalDate getPeriodTo() {
        return periodTo;
    }

    public List<ImportIssue> getIssues() {
        return issues;
    }
}
