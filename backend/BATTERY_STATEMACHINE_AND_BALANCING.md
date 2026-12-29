# Battery State Machine and Grid Balancing Engine

This document describes the runtime execution flow, configuration, protocol contract, and architectural decisions for GridWeaver's backend battery state machine and zone balancing engine.

## Spring State Machine Compatibility Decision

`backend/pom.xml` uses **Spring Boot 4.2.0** (Spring Framework 7, Jakarta EE 11, Jackson 3 `tools.jackson`).

Before modifying Maven dependencies, we verified that `spring-statemachine` has been moved to `spring-attic/spring-statemachine` (archived July 2026) and its `4.0.x` releases (`4.0.1`–`4.0.3`) target Spring Boot `3.5.x` / Spring Framework `6.2.x` only. There is no Spring Boot 4 / Spring Framework 7 compatible release.

To avoid downgrading the entire monorepo or introducing an incompatible archived dependency, `backend/pom.xml` was left unchanged and the battery state machine was implemented as a **stateless, immutable transition-table engine** following the same separation of concerns:

- `statemachine/config/BatteryStateMachineConfig` — declarative immutable table of all 10 battery transitions.
- `statemachine/guard/{ChargingGuard,DischargingGuard,FaultRecoveryGuard}` — transition eligibility guards.
- `statemachine/action/{ChargingAction,DischargingAction,StopAction,FaultAction}` — command dispatch and fault isolation actions.
- `statemachine/listener/BatteryStateMachineListener` — structured logging and `StateTransitionLog` auditing (`REQUESTED`, `REJECTED`, `FAULT`, `RECOVERY`).
- `Service/BatteryStateMachineService` — striped `ReentrantLock` serialization per battery (constant memory, no thread per battery), independent per-battery logical state, same-direction power target adjustment, and `currentState` vs. `desiredState` reconciliation.

## Execution Flow

```mermaid
flowchart LR
    T[TCP Socket Telemetry<br/>ConnectionHandler] --> TS[Solar / Battery / SmartMeter<br/>TelemetryService]
    TS --> DB[(MySQL / JPA)]
    TS --> CMD[NodeCommandDispatcher<br/>ACK & Reconciliation]
    TS --> AGG[GridZoneAggregationService<br/>O(1) Incremental ZoneSnapshot]
    TS -->|Fault / FULL / LOW| SM[BatteryStateMachineService]
    AGG -->|dirtyZones| SCH[GridBalancingScheduler<br/>500 ms]
    SCH --> BAL[GridBalancingService<br/>Greedy SOC Allocation]
    BAL --> SM
    SM --> CMD
    CMD -->|DeviceSession.sendMessage| DEV[Authenticated TCP Device]
    CMD --> LOG[(ControlCommand &<br/>StateTransitionLog)]
```

1. **Telemetry ingestion** (`SolarTelemetryService`, `BatteryTelemetryService`, `SmartMeterTelemetryService`):
   - Persists device readings in a short `@Transactional` block (no socket I/O inside DB transactions).
   - Reconciles any active `ControlCommand` and records confirmed device transitions (`CONFIRMED`, `FAULT`, `RECOVERY`) in `StateTransitionLog`.
   - Applies O(1) incremental deltas (`total - previous + latest`) inside a per-zone `ReentrantLock` in `GridZoneAggregationService`.
   - Ignores duplicate/out-of-order frames (`sessionId` + `sequenceNumber` / `deviceTimestamp`) while allowing sequence reset on reconnect with a new `sessionId`.
   - Keeps a disconnected `SmartMeter`'s last known consumption in `totalPowerConsumption` instead of assuming zero demand.
   - Bypasses periodic scheduling for critical battery events (`FAULT_DETECTED`, `FAULT_CLEARED` when explicitly reported, `BATTERY_FULL`, `BATTERY_LOW`).

2. **Grid balancing** (`GridBalancingScheduler` + `GridBalancingService`):
   - Drains `dirtyZones` every `evaluation-interval-ms` (`500 ms`) and evaluates independent zones concurrently using the virtual-thread `ExecutorService`, with a non-blocking per-zone `tryLock()` preventing overlapping evaluations.
   - Uses `preBatteryBalance = totalPowerGeneration - totalPowerConsumption` for hysteresis/deadband decisions:
     - `>= chargingActivationThresholdKw` (`5 kW`) -> `SURPLUS_CHARGING` (prioritizes lower SOC).
     - `<= -dischargingActivationThresholdKw` (`-5 kW`) or optional peak-load rule -> `DEFICIT_DISCHARGING` (prioritizes higher SOC).
     - `|balance| <= stopThresholdKw` (`2 kW`) -> `BALANCED_STOP`.
     - Otherwise -> `DEADBAND_HOLD`.
   - Accounts for existing same-direction battery output and pending commands using absolute target power so repeated cycles do not double-allocate.
   - Enforces safe reversal: opposite-direction batteries receive `STOP_REQUEST` and must confirm `IDLE` telemetry before accepting the opposite command.
   - Reports any unallocated `remainingSurplusKw` / `remainingDeficitKw` when battery capacity or power limits are insufficient.

3. **Command delivery & acknowledgement** (`DeviceCommandService`, `NodeCommandDispatcher`, `ControlCommandPersistenceService`):
   - Sends newline-delimited JSON frames over existing authenticated `DeviceSession` sockets (synchronized per session with `ReentrantLock`).
   - Supports both legacy `accepted: true/false` and `status: "ACKNOWLEDGED" | "EXECUTED" | "FAILED" | "CANCELLED"` `COMMAND_ACK` frames.
   - Retries timed-out `SENT` commands reusing the original `commandId` up to `max-retries` (`2`), then marks `TIMED_OUT`.
   - Keeps `currentState` driven exclusively by confirmed `BatteryTelemetry` rather than command transmission or `COMMAND_ACK`.

## Configuration (`gridweaver.balancing.*`)

All thresholds are externalized in `application.yaml` via `GridBalancingProperties`:

| Property | Default | Description |
|---|---:|---|
| `charging-activation-threshold-kw` | `5.0` | Minimum surplus to begin charging |
| `discharging-activation-threshold-kw` | `5.0` | Minimum deficit to begin discharging |
| `stop-threshold-kw` | `2.0` | Deadband below which running batteries stop |
| `min-battery-soc-pct` | `20.0` | Fallback min SOC when node threshold is unset |
| `max-battery-soc-pct` | `95.0` | Fallback max SOC when node threshold is unset |
| `evaluation-interval-ms` | `500` | Dirty-zone scheduler interval |
| `control-interval-ms` | `500` | Control window for energy-limited power caps |
| `telemetry-max-age-ms` | `30000` | Max telemetry age allowed by guards |
| `max-battery-temperature-c` | `60.0` | Thermal fault detection threshold |
| `significant-delta-kw` | `2.0` | Minimum reading delta to mark a zone dirty |
| `reconciliation-timeout-ms` | `15000` | Max `currentState != desiredState` mismatch duration |
| `power-adjustment-tolerance-kw` | `0.5` | Deadband for adjusting an active target power |
| `peak-load-threshold-pct` | `80.0` | Optional peak-load rule when `rated-grid-capacity-kw > 0` |
| `rated-grid-capacity-kw` | `0.0` | Rated zone capacity (`0` disables peak-load rule) |
| `lock-stripes` | `1024` | Fixed lock-stripe count for per-battery serialization |
| `scheduler-enabled` | `true` | Enables/disables periodic scheduled balancing |

## Remaining Limitations

- **Database writes on hot telemetry path:** Telemetry services still persist each reading synchronously via JPA (`findById` + `save`). Reaching 100,000 concurrent devices will require batching/buffering DB writes (or placing Kafka ingestion between the TCP gateway and persistence).
- **No benchmark claim:** Unit/integration tests verify correctness on H2 (`MODE=MySQL`); throughput, latency, and RAM targets for 100,000 concurrent connections have not been benchmarked.
- **Kafka not wired:** Per project ownership, Kafka remains decoupled; the new telemetry services (`SolarTelemetryService`, `BatteryTelemetryService`, `SmartMeterTelemetryService`) provide clean entry points for a future Kafka consumer.
- **Optional `GridZone` registration field:** Registration DTOs do not yet accept `zoneId`; nodes are associated with a `GridZone` via `node.setGridZone(zone)`.
