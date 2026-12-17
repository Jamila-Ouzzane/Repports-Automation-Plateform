package com.automation.reporting.data;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** A defect row stored after a successful import. */
@Entity
@Table(name = "defect_entry", indexes = @Index(name = "idx_defect_date", columnList = "inspection_date"))
public class DefectEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "batch_id", nullable = false)
    private Long batchId;

    @Column(name = "inspection_date", nullable = false)
    private LocalDate date;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Shift shift;

    @Column(nullable = false, length = 50)
    private String line;

    @Column(nullable = false, length = 100)
    private String reference;

    @Column(nullable = false, length = 100)
    private String defectType;

    @Column(nullable = false, length = 100)
    private String station;

    @Column(name = "defect_count", nullable = false)
    private int count;

    protected DefectEntry() {
    }

    public DefectEntry(long batchId, DefectRecord r) {
        this.batchId = batchId;
        this.date = r.date();
        this.shift = r.shift();
        this.line = r.line();
        this.reference = r.reference();
        this.defectType = r.defectType();
        this.station = r.station();
        this.count = r.count();
    }

    public DefectRecord toRecord() {
        return new DefectRecord(date, shift, line, reference, defectType, station, count);
    }
}
