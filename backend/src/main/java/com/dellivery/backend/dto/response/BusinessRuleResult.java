package com.dellivery.backend.dto.response;

public record BusinessRuleResult(
        boolean valid,
        String code,
        String message
) {

    public static BusinessRuleResult success(String message) {
        return new BusinessRuleResult(
                true,
                "VALID",
                message
        );
    }

    public static BusinessRuleResult failure(
            String code,
            String message
    ) {
        return new BusinessRuleResult(
                false,
                code,
                message
        );
    }
}
