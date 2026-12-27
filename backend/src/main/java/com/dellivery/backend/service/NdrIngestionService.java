
package com.dellivery.backend.service;

import com.dellivery.backend.dto.response.NdrImportSummary;

import com.dellivery.backend.integration.tms.TmsClient;
import com.dellivery.backend.integration.tms.TmsNdrMapper;

import com.dellivery.backend.integration.tms.dto.TmsNdrPage;

import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Service;

import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class NdrIngestionService {

    private static final Logger log =
            LoggerFactory.getLogger(NdrIngestionService.class);

    private static final int PAGE_SIZE = 50;

    private static final int MAX_PAGES = 1000;

    private static final List<String> STATUSES =
            List.of("open", "closed");

    private final TmsClient tmsClient;
    private final TmsNdrMapper ndrMapper;
    private final NdrPagePersistenceService persistenceService;
    private final ReentrantLock syncLock = new ReentrantLock();

    public NdrIngestionService(
            TmsClient tmsClient,
            TmsNdrMapper ndrMapper,
            NdrPagePersistenceService persistenceService
    ) {
        this.tmsClient = tmsClient;
        this.ndrMapper = ndrMapper;
        this.persistenceService = persistenceService;
    }

    // ==========================================
    // IMPORT BOTH OPEN AND CLOSED NDR EVENTS
    // ==========================================

    public NdrImportSummary syncAll() {

        if (!syncLock.tryLock()) {
            throw new IllegalStateException(
                    "An NDR synchronization is already running"
            );
        }

        try {
            return syncAllInternal();
        } finally {
            syncLock.unlock();
        }
    }

    private NdrImportSummary syncAllInternal() {

        List<NdrImportSummary.StatusImportSummary> results =
                new ArrayList<>();

        for (String status : STATUSES) {

            results.add(syncStatusInternal(status));
        }

        int pages = 0;
        int received = 0;
        int inserted = 0;
        int updated = 0;
        long reportedTotal = 0;

        for (var result : results) {

            pages += result.pagesFetched();
            received += result.recordsReceived();

            inserted += result.inserted();
            updated += result.updated();

            reportedTotal += result.tmsReportedTotal();
        }

        return new NdrImportSummary(
                pages,
                received,
                inserted,
                updated,
                reportedTotal,
                List.copyOf(results),
                Instant.now()
        );
    }

    // ==========================================
    // IMPORT ONE SOURCE STATUS
    // ==========================================

    public NdrImportSummary.StatusImportSummary syncStatus(
            String status
    ) {

        if (!syncLock.tryLock()) {
            throw new IllegalStateException(
                    "An NDR synchronization is already running"
            );
        }

        try {
            return syncStatusInternal(status);
        } finally {
            syncLock.unlock();
        }
    }

    private NdrImportSummary.StatusImportSummary syncStatusInternal(
            String status
    ) {

        if (!STATUSES.contains(status)) {

            throw new IllegalArgumentException(
                    "Status must be open or closed"
            );
        }

        String syncName = "ndr-" + status;

        int currentPage = 1;

        int pagesFetched = 0;
        int recordsReceived = 0;
        int inserted = 0;
        int updated = 0;

        long reportedTotal = 0;

        Set<Integer> visitedPages = new HashSet<>();

        log.info("Starting NDR sync for source status: {}", status);

        try {

            while (true) {

                if (pagesFetched >= MAX_PAGES) {

                    throw new IllegalStateException(
                            "Maximum NDR pagination limit exceeded"
                    );
                }

                if (!visitedPages.add(currentPage)) {

                    throw new IllegalStateException(
                            "Repeated TMS page detected"
                    );
                }

                // 1. Fetch page from TMS.
                JsonNode response = tmsClient.getNdrPage(
                        status,
                        currentPage,
                        PAGE_SIZE
                );

                // 2. Convert JSON into DTO.
                TmsNdrPage page = ndrMapper.toPage(response);

                if (page.page() != currentPage) {

                    throw new IllegalStateException(
                            "TMS returned an unexpected page number"
                    );
                }

                if (page.perPage() != PAGE_SIZE) {

                    throw new IllegalStateException(
                            "TMS returned an unexpected page size"
                    );
                }

                if (pagesFetched == 0) {
                    reportedTotal = page.total();
                }

                // 3. Persist this page in one transaction.
                NdrPagePersistenceService.PagePersistResult result =
                        persistenceService.persistPage(
                                syncName,
                                status,
                                currentPage,
                                page.records()
                        );

                pagesFetched++;
                recordsReceived += result.received();

                inserted += result.inserted();
                updated += result.updated();

                log.info(
                        "NDR sync page completed. Status={}, Page={}, "
                                + "Received={}, Inserted={}, Updated={}",
                        status,
                        currentPage,
                        result.received(),
                        result.inserted(),
                        result.updated()
                );

                // 4. Follow next_page.
                Integer nextPage = page.nextPage();

                if (nextPage == null) {
                    break;
                }

                currentPage = nextPage;
            }

            // 5. Mark sync successful.
            persistenceService.markCompleted(syncName);

            log.info(
                    "NDR sync completed. Status={}, Pages={}, "
                            + "Records={}, Inserted={}, Updated={}",
                    status,
                    pagesFetched,
                    recordsReceived,
                    inserted,
                    updated
            );

            return new NdrImportSummary.StatusImportSummary(
                    status,
                    pagesFetched,
                    recordsReceived,
                    inserted,
                    updated,
                    reportedTotal
            );

        } catch (RuntimeException exception) {

            persistenceService.markFailed(syncName);

            log.error(
                    "NDR sync failed. Status={}, Last page={}, Type={}",
                    status,
                    currentPage,
                    exception.getClass().getSimpleName()
            );

            throw exception;
        }
    }
}
