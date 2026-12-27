
package com.dellivery.backend.service;

import com.dellivery.backend.entity.Brand;
import com.dellivery.backend.entity.Shipment;
import com.dellivery.backend.entity.NdrEvent;

import com.dellivery.backend.repository.BrandRepository;
import com.dellivery.backend.repository.ShipmentRepository;
import com.dellivery.backend.repository.NdrRepository;

import com.dellivery.backend.integration.tms.dto.TmsNdrRecord;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class NdrPagePersistenceService {

    private final BrandRepository brandRepository;
    private final ShipmentRepository shipmentRepository;
    private final NdrRepository ndrRepository;
    private final JdbcTemplate jdbcTemplate;

    public NdrPagePersistenceService(
            BrandRepository brandRepository,
            ShipmentRepository shipmentRepository,
            NdrRepository ndrRepository,
            JdbcTemplate jdbcTemplate
    ) {
        this.brandRepository = brandRepository;
        this.shipmentRepository = shipmentRepository;
        this.ndrRepository = ndrRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public PagePersistResult persistPage(
            String syncName,
            String sourceStatus,
            int pageNumber,
            List<TmsNdrRecord> records
    ) {

        int inserted = 0;
        int updated = 0;

        // Avoid repeated brand lookups within the same page.
        Map<String, Brand> brandCache = new HashMap<>();

        for (TmsNdrRecord record : records) {

            // 1. Find or create brand.
            Brand brand = brandCache.computeIfAbsent(
                    record.brand(),
                    name -> brandRepository.findByName(name)
                            .orElseGet(() ->
                                    brandRepository.save(
                                            new Brand(name)
                                    )
                            )
            );

            // 2. Find or create shipment using AWB.
            Shipment shipment = shipmentRepository
                    .findByAwb(record.awb())
                    .orElseGet(() -> new Shipment(record.awb()));

            updateShipment(shipment, record, brand);

            shipment = shipmentRepository.save(shipment);

            // 3. Find or create NDR using TMS NDR ID.
            NdrEvent ndrEvent = ndrRepository
                    .findByTmsNdrId(record.ndrId())
                    .orElseGet(NdrEvent::new);

            boolean isNew = ndrEvent.getId() == null;

            updateNdr(
                    ndrEvent,
                    record,
                    shipment,
                    sourceStatus
            );

            ndrRepository.save(ndrEvent);

            if (isNew) {
                inserted++;
            } else {
                updated++;
            }
        }

        // 4. Save polling progress in the same transaction.
        jdbcTemplate.update("""
                INSERT INTO tms_sync_state
                    (sync_name, last_page, status, updated_at)
                VALUES (?, ?, 'RUNNING', NOW())
                ON CONFLICT (sync_name)
                DO UPDATE SET
                    last_page = EXCLUDED.last_page,
                    status = 'RUNNING',
                    updated_at = NOW()
                """,
                syncName,
                pageNumber
        );

        return new PagePersistResult(
                records.size(),
                inserted,
                updated
        );
    }

    private void updateShipment(
            Shipment shipment,
            TmsNdrRecord record,
            Brand brand
    ) {

        shipment.setBrand(brand);

        if (record.customerName() != null) {
            shipment.setCustomerName(record.customerName());
        }

        if (record.customerPhone() != null) {
            shipment.setCustomerPhone(record.customerPhone());
        }

        if (record.preferredLanguage() != null) {
            shipment.setPreferredLanguage(
                    record.preferredLanguage()
            );
        }

        if (record.addressLine1() != null) {
            shipment.setAddressLine1(record.addressLine1());
        }

        if (record.city() != null) {
            shipment.setCity(record.city());
        }

        if (record.pincode() != null) {
            shipment.setPincode(record.pincode());
        }

        if (record.paymentMode() != null) {
            shipment.setPaymentMode(record.paymentMode());
        }

        if (record.codAmount() != null) {
            shipment.setCodAmount(record.codAmount());
        }

        if (shipment.getShipmentStatus() == null
                || "UNKNOWN".equals(shipment.getShipmentStatus())) {

            shipment.setShipmentStatus("NDR");
        }
    }

    private void updateNdr(
            NdrEvent event,
            TmsNdrRecord record,
            Shipment shipment,
            String sourceStatus
    ) {

        event.setTmsNdrId(record.ndrId());
        event.setShipment(shipment);

        event.setReasonCode(record.reasonCode());
        event.setCourierRemark(record.courierRemark());

        event.setAttemptNo(record.attemptNo());
        event.setAttemptedAt(record.attemptedAt());

        event.setSourceStatus(sourceStatus);

        // Do NOT reset processingStatus when updating
        // an already imported NDR.
        //
        // rawPayload intentionally remains null because
        // the original payload contains customer PII.
    }

    @Transactional
    public void markCompleted(String syncName) {

        jdbcTemplate.update("""
                INSERT INTO tms_sync_state
                    (sync_name, status, last_successful_sync_at, updated_at)
                VALUES (?, 'SUCCEEDED', NOW(), NOW())
                ON CONFLICT (sync_name)
                DO UPDATE SET
                    status = 'SUCCEEDED',
                    last_successful_sync_at = NOW(),
                    updated_at = NOW()
                """,
                syncName
        );
    }

    @Transactional
    public void markFailed(String syncName) {

        jdbcTemplate.update("""
                INSERT INTO tms_sync_state
                    (sync_name, status, updated_at)
                VALUES (?, 'FAILED', NOW())
                ON CONFLICT (sync_name)
                DO UPDATE SET
                    status = 'FAILED',
                    updated_at = NOW()
                """,
                syncName
        );
    }

    public record PagePersistResult(
            int received,
            int inserted,
            int updated
    ) {}
}
