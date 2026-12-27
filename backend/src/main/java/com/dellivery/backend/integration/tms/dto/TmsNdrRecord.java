package com.dellivery.backend.integration.tms.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record TmsNdrRecord(

        String ndrId,
        String awb,
        String brand,

        String reasonCode,
        String courierRemark,

        Integer attemptNo,
        Instant attemptedAt,

        String paymentMode,
        BigDecimal codAmount,

        String customerName,
        String customerPhone,
        String preferredLanguage,

        String addressLine1,
        String city,
        String pincode

) {
}