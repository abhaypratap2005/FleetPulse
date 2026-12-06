package com.ord.ordsystem.integration;

import com.ord.ordsystem.domain.*;
import com.ord.ordsystem.repository.DeliveryRepository;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.*;

@DisplayName("DeliveryRepository — integration tests")
class DeliveryRepositoryIT extends AbstractIntegrationTest {

    @Autowired DeliveryRepository deliveryRepo;

    @BeforeEach
    void clean() {
        deliveryRepo.deleteAll();
    }

    private Delivery makeDelivery(String ref, DeliveryStatus status, DeliveryPriority priority) {
        Delivery d = new Delivery(ref, priority, 12.97, 77.59, 12.98, 77.60, null, null);
        d.setStatus(status);
        return deliveryRepo.save(d);
    }

    @Test
    @DisplayName("persists and retrieves a delivery")
    void persistAndFind() {
        Delivery d = makeDelivery("REF-001", DeliveryStatus.PENDING, DeliveryPriority.NORMAL);
        var found = deliveryRepo.findById(d.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getReference()).isEqualTo("REF-001");
    }

    @Test
    @DisplayName("enforces unique reference constraint")
    void uniqueReference() {
        deliveryRepo.save(new Delivery("DUP-REF", DeliveryPriority.LOW, 12.9, 77.5, 12.8, 77.4, null, null));
        deliveryRepo.save(new Delivery("DUP-REF", DeliveryPriority.HIGH, 12.9, 77.5, 12.8, 77.4, null, null));
        assertThatThrownBy(() -> deliveryRepo.flush())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("findByStatus returns paginated results filtered by status")
    void findByStatus_paginated() {
        makeDelivery("S-001", DeliveryStatus.PENDING, DeliveryPriority.NORMAL);
        makeDelivery("S-002", DeliveryStatus.PENDING, DeliveryPriority.HIGH);
        makeDelivery("S-003", DeliveryStatus.ASSIGNED, DeliveryPriority.NORMAL);

        Page<Delivery> page = deliveryRepo.findByStatus(
                DeliveryStatus.PENDING, PageRequest.of(0, 10, Sort.by("createdAt").descending()));
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent()).allMatch(d -> d.getStatus() == DeliveryStatus.PENDING);
    }

    @Test
    @DisplayName("findByStatusAndPriority applies both filters")
    void findByStatusAndPriority() {
        makeDelivery("SP-001", DeliveryStatus.PENDING, DeliveryPriority.HIGH);
        makeDelivery("SP-002", DeliveryStatus.PENDING, DeliveryPriority.NORMAL);
        makeDelivery("SP-003", DeliveryStatus.ASSIGNED, DeliveryPriority.HIGH);

        Page<Delivery> page = deliveryRepo.findByStatusAndPriority(
                DeliveryStatus.PENDING, DeliveryPriority.HIGH,
                PageRequest.of(0, 10));
        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().get(0).getReference()).isEqualTo("SP-001");
    }
}
