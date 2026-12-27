package com.dellivery.backend.repository;

import com.dellivery.backend.entity.NdrEvent;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NdrRepository
        extends JpaRepository<NdrEvent, UUID> {

    Optional<NdrEvent> findByTmsNdrId(String tmsNdrId);

    boolean existsByTmsNdrId(String tmsNdrId);

    List<NdrEvent> findByProcessingStatusOrderByAttemptedAtAsc(
            String processingStatus
    );

    Optional<NdrEvent> findFirstByShipment_IdOrderByCreatedAtDesc(
            UUID shipmentId
    );

    @Query("""
            select n from NdrEvent n
            join fetch n.shipment s
            left join fetch s.brand
            order by n.attemptedAt desc nulls last, n.createdAt desc
            """)
    List<NdrEvent> findAllWithShipmentAndBrandOrderByAttemptedAtDesc();
}