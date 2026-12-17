package com.automation.reporting.schedule;

/** A schedule that cannot be saved; {@link #getField()} names the form field when there is one. */
public class ScheduleException extends RuntimeException {

    private final String field;

    public ScheduleException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
