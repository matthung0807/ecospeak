package com.matthung.ecospeak.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import tools.jackson.databind.json.JsonMapper;

class HistoryLifetimeTests {
    @TempDir
    Path directory;

    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan("com.matthung.ecospeak.entity")
    @EnableJpaRepositories("com.matthung.ecospeak.repository")
    @EnableTransactionManagement
    @PropertySource("classpath:lifetime-test.properties")
    @Import({ HistoryService.class, HistoryRepository.class, HistoryTransaction.class })
    static class StorageContext {
        @Bean(destroyMethod = "close")
        HikariDataSource dataSource() throws Exception {
            var properties = new java.util.Properties();
            try (var stream = new ClassPathResource("application-local.properties").getInputStream()) {
                properties.load(stream);
            }
            var datasource = new HikariDataSource();
            datasource.setJdbcUrl(
                    properties
                            .getProperty("spring.datasource.url")
                            .replace("mem:ecospeak", "mem:lifetime-test"));
            datasource.setUsername("sa");
            datasource.setPassword("");
            return datasource;
        }

        @Bean
        JdbcTemplate jdbc(HikariDataSource datasource) {
            return new JdbcTemplate(datasource);
        }

        @Bean
        JsonMapper mapper() {
            return JsonMapper.builder().build();
        }
    }

    @Test
    void closingContextDestroysDatabaseWithoutCreatingFiles() throws Exception {
        String previous = System.getProperty("user.dir");
        UUID id;
        try {
            System.setProperty("user.dir", directory.toString());
            try (var first = new AnnotationConfigApplicationContext(StorageContext.class)) {
                assertTrue(
                        first.getBean(HikariDataSource.class)
                                .getJdbcUrl()
                                .startsWith("jdbc:h2:mem:"));
                id = first.getBean(HistoryService.class)
                        .save(
                                "scenario",
                                HistoryIntegrationTests.content("topic"),
                                Instant.now());
                assertTrue(first.getBean(HistoryService.class).find(id).isPresent());
                first.getBean(JdbcTemplate.class)
                        .update(
                                "INSERT INTO dialogue_generation_request (id, scenario,"
                                        + " reserved_at, daily_period_start, weekly_period_start,"
                                        + " attempt_token, state) VALUES (?, 'scenario',"
                                        + " CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, ?,"
                                        + " 'succeeded')",
                                UUID.randomUUID().toString(),
                                UUID.randomUUID().toString());
            }
            try (var restarted = new AnnotationConfigApplicationContext(StorageContext.class)) {
                assertTrue(restarted.getBean(HistoryService.class).list().isEmpty());
                assertTrue(restarted.getBean(HistoryService.class).find(id).isEmpty());
                assertEquals(
                        0,
                        restarted
                                .getBean(JdbcTemplate.class)
                                .queryForObject(
                                        "SELECT COUNT(*) FROM dialogue_generation_request",
                                        Integer.class));
            }
            try (var files = Files.list(directory)) {
                assertEquals(0, files.count());
            }
        } finally {
            System.setProperty("user.dir", previous);
        }
    }
}
