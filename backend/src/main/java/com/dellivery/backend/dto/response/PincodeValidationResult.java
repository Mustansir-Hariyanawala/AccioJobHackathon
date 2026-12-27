package com.dellivery.backend.dto.response;

public record PincodeValidationResult(
        boolean valid,
        boolean serviceable,
        String code,
        String message
) {

    public static PincodeValidationResult success() {
        return new PincodeValidationResult(
                true,
                true,
                "PINCODE_SERVICEABLE",
                "The pincode is valid and serviceable."
        );
    }

    public static PincodeValidationResult failure(
            String code,
            String message
    ) {
        return new PincodeValidationResult(
                false,
                false,
                code,
                message
        );
    }
}