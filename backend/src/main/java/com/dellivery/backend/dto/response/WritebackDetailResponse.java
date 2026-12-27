package com.dellivery.backend.dto.response;

import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

public record WritebackDetailResponse(
        UUID id,
        String awb,
        String operationType,
        String status,
        String idempotencyKey,
        int attemptCount,
        JsonNode requestPayload,
        String lastError,
        Instant nextRetryAt,
        Instant createdAt,
        Instant updatedAt
) {
}
