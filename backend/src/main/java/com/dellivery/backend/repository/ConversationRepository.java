package com.dellivery.backend.repository;

import com.dellivery.backend.entity.Conversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConversationRepository
        extends JpaRepository<Conversation, UUID> {

    Optional<Conversation> findFirstByShipment_IdAndStatusOrderByStartedAtDesc(
            UUID shipmentId,
            String status
    );

    Optional<Conversation> findFirstByShipment_IdOrderByStartedAtDesc(
            UUID shipmentId
    );

    @Query("""
            select c from Conversation c
            join fetch c.shipment s
            left join fetch s.brand
            order by c.updatedAt desc
            """)
    List<Conversation> findAllWithShipmentAndBrandOrderByUpdatedAtDesc();
}