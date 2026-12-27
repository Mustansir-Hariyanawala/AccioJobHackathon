package com.dellivery.backend.repository;

import com.dellivery.backend.entity.TimelineEvent;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TimelineRepository
        extends JpaRepository<TimelineEvent, UUID> {

    List<TimelineEvent> findAllByShipment_IdOrderByCreatedAtAsc(
            UUID shipmentId
    );
}