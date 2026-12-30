package com.gridweaver.backend.Repository;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gridweaver.backend.Entity.SolarNode;
public interface SolarNodeRepository extends JpaRepository<SolarNode,UUID> {
    Optional<SolarNode> findByDeviceIdentifier(String deviceIdentifier);

    boolean existsById(UUID id);
}
