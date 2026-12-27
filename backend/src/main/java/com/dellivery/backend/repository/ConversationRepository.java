package com.dellivery.backend.repository;

import com.dellivery.backend.entity.Conversation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ConversationRepository
        extends JpaRepository<Conversation, UUID> {

    Optional<Conversation> findFirstByShipment_IdAndStatusOrderByStartedAtDesc(
            UUID shipmentId,
            String status
    );
}