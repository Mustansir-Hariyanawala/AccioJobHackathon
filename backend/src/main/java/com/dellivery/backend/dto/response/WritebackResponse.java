package com.dellivery.backend.dto.response;

import java.time.Instant;
import java.util.UUID;

public record WritebackResponse(
        UUID operationId,
        String awb,
        String operationType,
        String status,
        int attemptCount,
        Instant createdAt,
        Instant updatedAt
) {
}