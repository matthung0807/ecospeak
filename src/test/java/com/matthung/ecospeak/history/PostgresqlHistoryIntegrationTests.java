package com.matthung.ecospeak.history;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = {
    "ecospeak.audio.directory=target/postgresql-history-audio-tests"
})
@ActiveProfiles("prod")
class PostgresqlHistoryIntegrationTests extends HistoryIntegrationTests {
}
