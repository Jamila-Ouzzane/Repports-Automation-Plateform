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

/** A production row stored after a successful import. */
@Entity
@Table(name = "production_entry", indexes = @Index(name = "idx_production_date", columnList = "production_date"))
public class ProductionEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "batch_id", nullable = false)
    private Long batchId;

    @Column(name = "production_date", nullable = false)
    private LocalDate date;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Shift shift;

    @Column(nullable = false, length = 50)
    private String line;

    @Column(nullable = false, length = 100)
    private String project;

    @Column(nullable = false, length = 100)
    private String reference;

    private int qtyTarget;
    private int qtyProduced;
    private int qtyDefects;
    private int downtimeMin;

    protected ProductionEntry() {
    }

    public ProductionEntry(long batchId, ProductionRecord r) {
        this.batchId = batchId;
        this.date = r.date();
        this.shift = r.shift();
        this.line = r.line();
        this.project = r.project();
        this.reference = r.reference();
        this.qtyTarget = r.qtyTarget();
        this.qtyProduced = r.qtyProduced();
        this.qtyDefects = r.qtyDefects();
        this.downtimeMin = r.downtimeMin();
    }

    public ProductionRecord toRecord() {
        return new ProductionRecord(date, shift, line, project, reference,
                qtyTarget, qtyProduced, qtyDefects, downtimeMin);
    }
}
