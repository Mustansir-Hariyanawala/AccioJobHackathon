package com.dellivery.backend.repository;

import com.dellivery.backend.entity.Shipment;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ShipmentRepository
        extends JpaRepository<Shipment, UUID> {

    Optional<Shipment> findByAwb(String awb);
    
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Shipment s where s.awb = :awb")
    Optional<Shipment> findByAwbForUpdate(@Param("awb") String awb);
    
    boolean existsByAwb(String awb);
}