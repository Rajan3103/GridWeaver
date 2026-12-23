package com.gridweaver.simulator;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point for the standalone GridWeaver IoT Simulator and Kafka module.
 */
@SpringBootApplication
public class IoTSimulatorApplication {

    public static void main(String[] args) {
        SpringApplication.run(IoTSimulatorApplication.class, args);
    }
}
