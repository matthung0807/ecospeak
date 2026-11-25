package com.matthung.ecospeak;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.matthung.ecospeak.service.DialogueService;
import com.zaxxer.hikari.HikariDataSource;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@ActiveProfiles("prod")
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = "jdbc:postgresql:.*")
@EnabledIfEnvironmentVariable(named = "RUN_POSTGRES_IDLE_TEST", matches = "true")
class PostgresqlPoolIntegrationTests {
    @MockitoBean
    DialogueService dialogueService;

    @Autowired
    HikariDataSource dataSource;

    @Test
    void releasesIdleConnectionsAndReconnects() throws Exception {
        assertEquals(0, dataSource.getMinimumIdle());
        assertTrue(dataSource.getMaximumPoolSize() > 0);
        assertTrue(dataSource.getIdleTimeout() > 0);
        assertEquals(0, dataSource.getKeepaliveTime());
        try (var connection = dataSource.getConnection()) {
            assertTrue(connection.isValid(5));
        }
        Instant deadline = Instant.now().plus(Duration.ofSeconds(120));
        while (dataSource.getHikariPoolMXBean().getTotalConnections() != 0
                && Instant.now().isBefore(deadline)) {
            Thread.sleep(1000);
        }
        assertEquals(0, dataSource.getHikariPoolMXBean().getTotalConnections());
        try (var connection = dataSource.getConnection()) {
            assertTrue(connection.isValid(5));
        }
    }
}
