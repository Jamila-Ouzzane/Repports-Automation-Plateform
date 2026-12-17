package com.automation.reporting.schedule;

import com.automation.reporting.report.ReportFormat;
import com.automation.reporting.report.ReportType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.springframework.scheduling.support.CronExpression;

/** An automatic sending: which report, how often, to whom. */
@Entity
@Table(name = "report_schedule")
public class ReportSchedule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReportType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ReportFormat format;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Frequency frequency;

    @Column(name = "send_time", nullable = false)
    private LocalTime time;

    /** For weekly sendings. */
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private DayOfWeek dayOfWeek;

    /** For monthly sendings, 1 to 28 so that every month has it. */
    private Integer dayOfMonth;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "report_schedule_recipient", joinColumns = @JoinColumn(name = "schedule_id"))
    @OrderColumn(name = "position")
    @Column(name = "email", nullable = false, length = 150)
    private List<String> recipients = new ArrayList<>();

    private boolean enabled = true;

    /** Next sending; null when disabled. */
    private Instant nextRunAt;

    private Instant lastRunAt;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private RunStatus lastStatus;

    @Column(length = 500)
    private String lastMessage;

    /** Report of the last successful sending, in the history. */
    private Long lastReportId;

    @Column(nullable = false, length = 50)
    private String createdBy;

    protected ReportSchedule() {
    }

    public ReportSchedule(String createdBy) {
        this.createdBy = createdBy;
    }

    public CronExpression cron() {
        return frequency.cron(time, dayOfWeek, dayOfMonth);
    }

    public String describe() {
        return frequency.describe(time, dayOfWeek, dayOfMonth);
    }

    void recordRun(Instant at, RunStatus status, String message, Long reportId) {
        this.lastRunAt = at;
        this.lastStatus = status;
        this.lastMessage = message == null || message.length() <= 500 ? message : message.substring(0, 497) + "...";
        if (reportId != null) {
            this.lastReportId = reportId;
        }
    }

    public LocalDateTime getNextRunAtLocal() {
        return nextRunAt == null ? null : LocalDateTime.ofInstant(nextRunAt, ZoneId.systemDefault());
    }

    public LocalDateTime getLastRunAtLocal() {
        return lastRunAt == null ? null : LocalDateTime.ofInstant(lastRunAt, ZoneId.systemDefault());
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    void setName(String name) {
        this.name = name;
    }

    public ReportType getType() {
        return type;
    }

    void setType(ReportType type) {
        this.type = type;
    }

    public ReportFormat getFormat() {
        return format;
    }

    void setFormat(ReportFormat format) {
        this.format = format;
    }

    public Frequency getFrequency() {
        return frequency;
    }

    void setFrequency(Frequency frequency) {
        this.frequency = frequency;
    }

    public LocalTime getTime() {
        return time;
    }

    void setTime(LocalTime time) {
        this.time = time;
    }

    public DayOfWeek getDayOfWeek() {
        return dayOfWeek;
    }

    void setDayOfWeek(DayOfWeek dayOfWeek) {
        this.dayOfWeek = dayOfWeek;
    }

    public Integer getDayOfMonth() {
        return dayOfMonth;
    }

    void setDayOfMonth(Integer dayOfMonth) {
        this.dayOfMonth = dayOfMonth;
    }

    public List<String> getRecipients() {
        return recipients;
    }

    void setRecipients(List<String> recipients) {
        this.recipients.clear();
        this.recipients.addAll(recipients);
    }

    public boolean isEnabled() {
        return enabled;
    }

    void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Instant getNextRunAt() {
        return nextRunAt;
    }

    void setNextRunAt(Instant nextRunAt) {
        this.nextRunAt = nextRunAt;
    }

    public Instant getLastRunAt() {
        return lastRunAt;
    }

    public RunStatus getLastStatus() {
        return lastStatus;
    }

    public String getLastMessage() {
        return lastMessage;
    }

    public Long getLastReportId() {
        return lastReportId;
    }

    public String getCreatedBy() {
        return createdBy;
    }
}
