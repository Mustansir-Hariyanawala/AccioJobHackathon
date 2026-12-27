package com.dellivery.backend.dto.response;

import java.time.Instant;
import java.util.UUID;

public record MessageResponse(
        UUID id,
        String sender,
        String content,
        String language,
        Instant createdAt
) {
}