package com.dellivery.backend.integration.tms;

import com.dellivery.backend.dto.response.NdrImportSummary;
import com.dellivery.backend.service.NdrIngestionService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class TmsSyncScheduler {

    private static final Logger log =
            LoggerFactory.getLogger(TmsSyncScheduler.class);

    private final NdrIngestionService ndrIngestionService;

    /*
     * Prevent overlapping scheduled runs within this
     * application instance.
     */
    private final AtomicBoolean syncRunning =
            new AtomicBoolean(false);

    public TmsSyncScheduler(
            NdrIngestionService ndrIngestionService
    ) {
        this.ndrIngestionService = ndrIngestionService;
    }

    /**
     * Polls the TMS for open and closed NDRs.
     *
     * fixedDelay means the next run starts only after
     * the previous execution has completed.
     */
    @Scheduled(
            fixedDelayString =
                    "${dellivery.sync.poll-interval-ms:300000}",
            initialDelayString =
                    "${dellivery.sync.initial-delay-ms:30000}"
    )
    public void synchronizeNdrs() {

        if (!syncRunning.compareAndSet(false, true)) {
            log.info(
                    "Scheduled NDR synchronization skipped: previous run is still active"
            );
            return;
        }

        try {
            log.info("Starting scheduled TMS NDR synchronization");

            NdrImportSummary summary =
                    ndrIngestionService.syncAll();

            log.info(
                    "TMS NDR synchronization completed. " +
                    "pagesFetched={}, recordsReceived={}, " +
                    "ndrInserted={}, ndrUpdated={}",
                    summary.pagesFetched(),
                    summary.recordsReceived(),
                    summary.ndrInserted(),
                    summary.ndrUpdated()
            );

        } catch (Exception exception) {

            /*
             * Do not log the full exception message because
             * third-party errors may contain sensitive data.
             */
            log.error(
                    "Scheduled TMS NDR synchronization failed. exceptionType={}",
                    exception.getClass().getSimpleName()
            );

        } finally {
            syncRunning.set(false);
        }
    }
}