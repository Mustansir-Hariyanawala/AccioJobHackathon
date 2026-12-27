package com.dellivery.backend.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OpsConversationSummary(
        UUID id,
        String awb,
        String brandName,
        String customerName,
        String maskedPhone,
        String city,
        String pincode,
        String reasonCode,
        String courierRemark,
        Integer attemptNo,
        String paymentMode,
        BigDecimal codAmount,
        String shipmentStatus,
        String language,
        String status,
        String ownerType,
        boolean reminderSent,
        boolean customerOptedOut,
        long messageCount,
        String lastMessageSender,
        String lastMessagePreview,
        Instant lastMessageAt,
        String latestOutcome,
        String latestOutcomeStatus,
        Instant startedAt,
        Instant resolvedAt
) {
}
