package com.matthung.ecospeak.history;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = {
    "spring.datasource.url=${DB_URL}",
    "ecospeak.audio.directory=target/postgresql-history-audio-tests"
})
@ActiveProfiles("prod")
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = "jdbc:postgresql:.*")
@EnabledIfEnvironmentVariable(named = "RUN_POSTGRES_TESTS", matches = "true")
class PostgresqlHistoryIntegrationTests extends HistoryIntegrationTests {
}
