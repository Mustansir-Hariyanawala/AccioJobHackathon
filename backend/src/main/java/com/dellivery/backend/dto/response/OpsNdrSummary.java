package com.dellivery.backend.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OpsNdrSummary(
        UUID id,
        String tmsNdrId,
        String awb,
        String brandName,
        String customerName,
        String maskedPhone,
        String city,
        String pincode,
        String reasonCode,
        String courierRemark,
        Integer attemptNo,
        Instant attemptedAt,
        String sourceStatus,
        String processingStatus,
        String preferredLanguage,
        String paymentMode,
        BigDecimal codAmount,
        String shipmentStatus,
        boolean customerOptedOut,
        UUID conversationId,
        String conversationStatus,
        String conversationOwnerType
) {
}
