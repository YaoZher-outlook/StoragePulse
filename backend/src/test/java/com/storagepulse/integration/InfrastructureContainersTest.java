package com.storagepulse.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
@EnabledIfEnvironmentVariable(named = "RUN_STORAGEPULSE_INTEGRATION_TESTS", matches = "true")
class InfrastructureContainersTest {
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("storage_pulse").withUsername("storage_pulse").withPassword("StoragePulse@2026");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:8.2.7-alpine"))
            .withExposedPorts(6379);
    @Container static final GenericContainer<?> KAFKA = new GenericContainer<>(DockerImageName.parse("apache/kafka-native:3.9.1"))
            .withExposedPorts(9092);

    @Test
    void mysqlRedisAndKafkaAreReachableInContainers() {
        assertThat(MYSQL.isRunning()).isTrue();
        assertThat(REDIS.isRunning()).isTrue();
        assertThat(KAFKA.isRunning()).isTrue();
    }
}
