package com.automation.reporting.user;

/** A user management rule was broken. {@code field} is the form field concerned, or null. */
public class UserManagementException extends RuntimeException {

    private final String field;

    public UserManagementException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
