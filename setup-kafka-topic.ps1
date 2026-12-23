
$TopicName = "gridweaver.iot.events"
$Partitions = 3
$ReplicationFactor = 1

Write-Host "Checking Kafka container..."

$KafkaStatus = docker inspect -f '{{.State.Health.Status}}' gridweaver-kafka 2>$null

if ($KafkaStatus -ne "healthy") {
    Write-Host "Kafka is not healthy. Run: docker compose up -d"
    exit 1
}

Write-Host "Creating Kafka topic..."

docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh `
    --bootstrap-server localhost:9092 `
    --create `
    --if-not-exists `
    --topic $TopicName `
    --partitions $Partitions `
    --replication-factor $ReplicationFactor

if ($LASTEXITCODE -ne 0) {
    Write-Host "Topic creation failed."
    exit 1
}

Write-Host "Kafka topic setup completed successfully."