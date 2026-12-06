package com.ord.ordsystem.repository;

import com.ord.ordsystem.domain.Delivery;
import com.ord.ordsystem.domain.DeliveryPriority;
import com.ord.ordsystem.domain.DeliveryStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface DeliveryRepository extends JpaRepository<Delivery, UUID> {

    boolean existsByReference(String reference);

    // ── Paginated filtered list ────────────────────────────────

    Page<Delivery> findByStatus(DeliveryStatus status, Pageable pageable);

    Page<Delivery> findByPriority(DeliveryPriority priority, Pageable pageable);

    Page<Delivery> findByStatusAndPriority(DeliveryStatus status, DeliveryPriority priority, Pageable pageable);
}
