package com.dellivery.backend.dto.response;

import java.util.Map;

public record OpsMetricsResponse(
        long totalNdrs,
        long openNdrs,
        long totalShipments,
        long contacted,
        long activeConversations,
        long resolvedConversations,
        long humanTakeoverCount,
        long optedOutCount,
        long reminderSentCount,
        long rescuedCount,
        long rtoCount,
        long failedWritebacks,
        double contactRatePercent,
        double resolutionRatePercent,
        double rescuedPercent,
        Double medianTimeToResolveMinutes,
        Double avgTimeToResolveMinutes,
        double estimatedRtoSavingsInr,
        double estimatedCostPerRescuedInr,
        double rtoSavingsPerShipmentInr,
        Map<String, Long> byReasonCode,
        Map<String, Long> byLanguage,
        Map<String, Long> byBrand,
        Map<String, Long> byOutcome
) {
}
