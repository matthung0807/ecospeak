package com.matthung.ecospeak.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class AuthConfigurationTests {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(AuthConfiguration.class);

    @Test
    void disabledNeedsNeitherProviderCredentialsNorDurableDatabase() {
        runner.run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void enabledRequiresBothCredentials() {
        runner.withPropertyValues("ecospeak.auth.enabled=true")
                .run(context -> assertThat(context.getStartupFailure())
                        .hasMessageContaining("GOOGLE_CLIENT_ID is required"));
        runner.withPropertyValues("ecospeak.auth.enabled=true", "GOOGLE_CLIENT_ID=test")
                .run(context -> assertThat(context.getStartupFailure())
                        .hasMessageContaining("GOOGLE_CLIENT_SECRET is required"));
    }

    @Test
    void enabledRejectsVolatileDatabaseAndAcceptsPostgresConfiguration() {
        var enabled = runner.withPropertyValues("ecospeak.auth.enabled=true",
                "GOOGLE_CLIENT_ID=test", "GOOGLE_CLIENT_SECRET=test");
        enabled.withPropertyValues("spring.datasource.url=jdbc:unsupported:volatile")
                .run(context -> assertThat(context.getStartupFailure())
                        .hasMessageContaining("Authentication requires durable PostgreSQL"));
        enabled.withPropertyValues("spring.datasource.url=jdbc:postgresql://localhost/test")
                .run(context -> assertThat(context).hasNotFailed());
    }
}
