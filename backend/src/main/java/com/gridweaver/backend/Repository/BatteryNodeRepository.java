package com.gridweaver.backend.Repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gridweaver.backend.Entity.BatteryNode;

public interface BatteryNodeRepository extends JpaRepository<BatteryNode,UUID> {
    Optional<BatteryNode> findByDeviceIdentifier(String deviceIdentifier);

    Optional<BatteryNode> findByDeviceId(UUID deviceId);

    boolean existsById(UUID id);

}
