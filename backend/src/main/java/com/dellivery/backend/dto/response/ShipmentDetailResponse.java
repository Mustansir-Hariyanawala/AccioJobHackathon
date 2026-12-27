package com.dellivery.backend.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ShipmentDetailResponse(
        UUID id,
        String awb,
        String brandName,
        String brandTone,
        String customerName,
        String maskedPhone,
        String preferredLanguage,
        String addressLine1,
        String landmark,
        String city,
        String pincode,
        String paymentMode,
        BigDecimal codAmount,
        String shipmentStatus,
        boolean customerOptedOut,
        UUID latestNdrId,
        String tmsNdrId,
        String reasonCode,
        String courierRemark,
        Integer attemptNo,
        Instant attemptedAt,
        String ndrSourceStatus,
        ConversationResponse latestConversation,
        List<WritebackDetailResponse> writebacks
) {
}
