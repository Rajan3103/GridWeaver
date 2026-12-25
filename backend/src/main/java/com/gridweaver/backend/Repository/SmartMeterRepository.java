package com.gridweaver.backend.Repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gridweaver.backend.Entity.SmartMeter;

public interface SmartMeterRepository extends JpaRepository<SmartMeter, UUID> {

    Optional<SmartMeter> findByDeviceIdentifier(String deviceIdentifier);
}
