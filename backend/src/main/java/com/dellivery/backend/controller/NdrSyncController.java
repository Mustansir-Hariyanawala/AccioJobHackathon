
package com.dellivery.backend.controller;

import com.dellivery.backend.dto.response.NdrImportSummary;
import com.dellivery.backend.service.NdrIngestionService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Locale;

@RestController
@RequestMapping("/api/v1/ndrs")
public class NdrSyncController {

    private final NdrIngestionService ingestionService;

    public NdrSyncController(
            NdrIngestionService ingestionService
    ) {
        this.ingestionService = ingestionService;
    }

    @PostMapping("/sync")
    public ResponseEntity<NdrImportSummary> syncNdrs(
            @RequestParam(defaultValue = "all") String status
    ) {

        String normalizedStatus = status
                .trim()
                .toLowerCase(Locale.ROOT);

        NdrImportSummary result;

        if ("all".equals(normalizedStatus)) {

            result = ingestionService.syncAll();

        } else {

            var statusResult = ingestionService.syncStatus(
                    normalizedStatus
            );

            result = new NdrImportSummary(
                    statusResult.pagesFetched(),
                    statusResult.recordsReceived(),
                    statusResult.inserted(),
                    statusResult.updated(),
                    statusResult.tmsReportedTotal(),
                    java.util.List.of(statusResult),
                    java.time.Instant.now()
            );
        }

        return ResponseEntity.ok(result);
    }
}
