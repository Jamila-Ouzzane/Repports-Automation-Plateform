package com.automation.reporting.web.admin;

import com.automation.reporting.report.ReportFormat;
import com.automation.reporting.report.ReportType;
import com.automation.reporting.schedule.Frequency;
import com.automation.reporting.schedule.ReportSchedule;
import com.automation.reporting.schedule.ScheduleRequest;
import java.time.DayOfWeek;
import java.time.LocalTime;
import org.springframework.format.annotation.DateTimeFormat;

/** Create / edit form of an automatic sending. The checks are done by ScheduleService. */
public class ScheduleForm {

    private Long id;
    private String name;
    private ReportType type = ReportType.PRODUCTION;
    private ReportFormat format = ReportFormat.PDF;
    private Frequency frequency = Frequency.DAILY;

    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime time = LocalTime.of(8, 0);

    private DayOfWeek dayOfWeek = DayOfWeek.MONDAY;
    private Integer dayOfMonth = 1;
    private String recipients;
    private boolean enabled = true;

    public static ScheduleForm from(ReportSchedule schedule) {
        ScheduleForm form = new ScheduleForm();
        form.id = schedule.getId();
        form.name = schedule.getName();
        form.type = schedule.getType();
        form.format = schedule.getFormat();
        form.frequency = schedule.getFrequency();
        form.time = schedule.getTime();
        if (schedule.getDayOfWeek() != null) {
            form.dayOfWeek = schedule.getDayOfWeek();
        }
        if (schedule.getDayOfMonth() != null) {
            form.dayOfMonth = schedule.getDayOfMonth();
        }
        form.recipients = String.join("\n", schedule.getRecipients());
        form.enabled = schedule.isEnabled();
        return form;
    }

    public ScheduleRequest toRequest() {
        return new ScheduleRequest(name, type, format, frequency, time, dayOfWeek, dayOfMonth, recipients, enabled);
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public ReportType getType() {
        return type;
    }

    public void setType(ReportType type) {
        this.type = type;
    }

    public ReportFormat getFormat() {
        return format;
    }

    public void setFormat(ReportFormat format) {
        this.format = format;
    }

    public Frequency getFrequency() {
        return frequency;
    }

    public void setFrequency(Frequency frequency) {
        this.frequency = frequency;
    }

    public LocalTime getTime() {
        return time;
    }

    public void setTime(LocalTime time) {
        this.time = time;
    }

    public DayOfWeek getDayOfWeek() {
        return dayOfWeek;
    }

    public void setDayOfWeek(DayOfWeek dayOfWeek) {
        this.dayOfWeek = dayOfWeek;
    }

    public Integer getDayOfMonth() {
        return dayOfMonth;
    }

    public void setDayOfMonth(Integer dayOfMonth) {
        this.dayOfMonth = dayOfMonth;
    }

    public String getRecipients() {
        return recipients;
    }

    public void setRecipients(String recipients) {
        this.recipients = recipients;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}
