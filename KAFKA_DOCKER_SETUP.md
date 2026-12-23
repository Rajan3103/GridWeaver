# GridWeaver – Kafka Docker Setup Guide

## 1. Overview

GridWeaver uses Apache Kafka for communication between IoT devices and the backend system.

Kafka runs inside Docker using Docker Compose.

## 2. Prerequisites

- Docker Desktop
- Docker Compose
- Git

Make sure Docker Desktop is running before starting Kafka.

## 3. Start Kafka

Open PowerShell in the GridWeaver project directory and run:

```bash
docker compose up -d
```

## 4. Check Kafka Status

```bash
docker compose ps
```

Kafka should show the status as healthy.

## 5. Create the Kafka Topic

```bash
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --create --if-not-exists --topic gridweaver.iot.events --partitions 3 --replication-factor 1
```

## 6. List Topics

```bash
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --list
```

## 7. Test Message Production

Open a terminal and run:

```bash
docker compose exec kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server localhost:9092 --topic gridweaver.iot.events
```

Enter a sample message:

```json
{"deviceId":"device-001","eventType":"POWER_UPDATE","timestamp":"2026-12-23T10:00:00Z","power":120}
```

## 8. Test Message Consumption

Open another terminal and run:

```bash
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic gridweaver.iot.events --from-beginning
```

The consumer should display the message sent by the producer.

## 9. Kafka Connection Details

| Setting | Value |
|---|---|
| Kafka container | gridweaver-kafka |
| Internal address | kafka:9092 |
| Host address | localhost:29092 |
| Topic | gridweaver.iot.events |
| Partitions | 3 |
| Replication factor | 1 |

Applications running inside Docker should use `kafka:9092`. Applications running directly on the host should use `localhost:29092`.

## 10. Stop Kafka

```bash
docker compose down
```

To stop Kafka without removing its container:

```bash
docker compose stop
```

Kafka data is stored in the Docker named volume `kafka_data`.