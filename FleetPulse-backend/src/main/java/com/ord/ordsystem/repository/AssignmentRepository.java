package com.ord.ordsystem.repository;
import com.ord.ordsystem.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface AssignmentRepository extends JpaRepository<DispatchAssignment, UUID> {
    boolean existsByDeliveryIdAndStatusIn(UUID deliveryId, Collection<AssignmentStatus> statuses);
    boolean existsByVehicleIdAndStatusIn(UUID vehicleId, Collection<AssignmentStatus> statuses);
    Optional<DispatchAssignment> findTopByDeliveryIdOrderByAssignedAtDesc(UUID deliveryId);
}
