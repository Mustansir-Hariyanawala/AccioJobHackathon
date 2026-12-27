package com.dellivery.backend.dto.response;

import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

public record TimelineEventResponse(
        UUID id,
        String eventType,
        String actorType,
        String description,
        JsonNode metadata,
        Instant createdAt
) {
}