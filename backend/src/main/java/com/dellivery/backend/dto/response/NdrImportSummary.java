
package com.dellivery.backend.dto.response;

import java.time.Instant;
import java.util.List;

public record NdrImportSummary(

        int pagesFetched,
        int recordsReceived,

        int ndrInserted,
        int ndrUpdated,

        long tmsReportedTotal,

        List<StatusImportSummary> statusSummaries,

        Instant completedAt

) {

    public record StatusImportSummary(

            String status,

            int pagesFetched,
            int recordsReceived,

            int inserted,
            int updated,

            long tmsReportedTotal

    ) {}
}
