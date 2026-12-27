package com.dellivery.backend.repository;

import com.dellivery.backend.entity.WritebackOperation;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WritebackRepository
        extends JpaRepository<WritebackOperation, UUID> {

    Optional<WritebackOperation> findByIdempotencyKey(
            String idempotencyKey
    );

    List<WritebackOperation> findAllByShipment_IdOrderByCreatedAtDesc(
            UUID shipmentId
    );

    List<WritebackOperation> findAllByStatusOrderByCreatedAtAsc(
            String status
    );

    @Query("""
        select w from WritebackOperation w
        join fetch w.shipment
        where w.id = :id
        """)
    Optional<WritebackOperation> findByIdWithShipment(
            @Param("id") UUID id
    );

    @Query("""
        select w from WritebackOperation w
        join fetch w.shipment s
        left join fetch s.brand
        order by w.updatedAt desc
        """)
    List<WritebackOperation> findAllWithShipmentOrderByUpdatedAtDesc();
}