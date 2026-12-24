package com.gridweaver.backend.Repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gridweaver.backend.Entity.SmartMeter;
import java.util.List;

public interface SmartMeterRepository extends JpaRepository<SmartMeter,UUID>{
Optional<SmartMeter> findByDeviceIdentifier(String deviceIdentifier);

Optional<SmartMeter> findById(UUID deviceId);

boolean existsById(UUID id);
}
