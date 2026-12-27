package com.dellivery.backend.dto.response;

import java.util.UUID;

public record BrandResponse(
        UUID id,
        String name,
        String tone,
        boolean active,
        long ndrCount,
        long conversationCount,
        long rescuedCount
) {
}
