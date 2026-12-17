package com.automation.reporting.erp;

/** The ERP cannot be read, or returned a value that cannot be used. */
public class ErpDataException extends RuntimeException {

    public ErpDataException(String message) {
        super(message);
    }

    public ErpDataException(String message, Throwable cause) {
        super(message, cause);
    }
}
