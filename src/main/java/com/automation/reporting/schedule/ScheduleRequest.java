package com.automation.reporting.schedule;

import com.automation.reporting.report.ReportFormat;
import com.automation.reporting.report.ReportType;
import java.time.DayOfWeek;
import java.time.LocalTime;

/** What the administrator sets for a schedule. Recipients are separated by commas, semicolons or lines. */
public record ScheduleRequest(String name, ReportType type, ReportFormat format, Frequency frequency,
                              LocalTime time, DayOfWeek dayOfWeek, Integer dayOfMonth, String recipients,
                              boolean enabled) {
}
