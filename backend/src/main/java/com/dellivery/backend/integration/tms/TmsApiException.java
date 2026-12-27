package com.dellivery.backend.integration.tms;

public class TmsApiException extends RuntimeException {

    private final String operation;
    private final int statusCode;

    public TmsApiException(
            String operation,
            int statusCode,
            Throwable cause
    ) {
        super(
                "TMS operation failed: " + operation
                        + ", status: " + statusCode,
                cause
        );

        this.operation = operation;
        this.statusCode = statusCode;
    }

    public String getOperation() {
        return operation;
    }

    public int getStatusCode() {
        return statusCode;
    }
}