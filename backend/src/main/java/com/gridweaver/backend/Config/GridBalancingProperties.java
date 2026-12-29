package com.gridweaver.backend.Config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@ConfigurationProperties(prefix = "gridweaver.balancing")
public class GridBalancingProperties {

    private double chargingActivationThresholdKw = 5.0;
    private double dischargingActivationThresholdKw = 5.0;
    private double stopThresholdKw = 2.0;
    private double minBatterySocPct = 20.0;
    private double maxBatterySocPct = 95.0;
    private long evaluationIntervalMs = 500L;
    private long controlIntervalMs = 500L;
    private long telemetryMaxAgeMs = 30000L;
    private double maxBatteryTemperatureC = 60.0;
    private double significantDeltaKw = 2.0;
    private long reconciliationTimeoutMs = 15000L;
    private double powerAdjustmentToleranceKw = 0.5;
    private double peakLoadThresholdPct = 80.0;
    private double ratedGridCapacityKw = 0.0;
    private int lockStripes = 1024;
    private boolean schedulerEnabled = true;
}
