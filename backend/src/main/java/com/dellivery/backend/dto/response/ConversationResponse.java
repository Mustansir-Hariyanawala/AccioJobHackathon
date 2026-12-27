package com.dellivery.backend.dto.response;

import java.time.Instant;
import java.util.UUID;

public record ConversationResponse(
        UUID id,
        String awb,
        String language,
        String status,
        String ownerType,
        boolean reminderSent,
        boolean customerOptedOut,
        Instant startedAt,
        Instant resolvedAt
) {
}