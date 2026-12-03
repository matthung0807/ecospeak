package com.matthung.ecospeak;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.core.env.PropertiesPropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;

class LocalDatabaseConfigurationTests {
    @Test
    void localProfilesResolveComposeDefaultsAndOverridesWhileProductionHasNoDefaults() throws Exception {
        for (String profile : new String[] {"local", "local-auth", "prod"}) {
            var properties = new Properties();
            try (var stream = new ClassPathResource("application-" + profile + ".properties").getInputStream()) {
                properties.load(stream);
            }
            var environment = new MockEnvironment();
            environment.getPropertySources().addLast(new PropertiesPropertySource("profile", properties));
            if (profile.equals("prod")) {
                assertThrows(IllegalArgumentException.class, () -> environment.getProperty("spring.datasource.url"));
            } else {
                assertEquals("jdbc:postgresql://localhost:5432/ecospeak",
                        environment.getProperty("spring.datasource.url"));
                assertEquals("ecospeak", environment.getProperty("spring.datasource.username"));
                assertEquals("ecospeak-local-only", environment.getProperty("spring.datasource.password"));
            }
            environment.setProperty("DB_URL", "jdbc:postgresql://external:5432/configured");
            environment.setProperty("DB_USERNAME", "configured-user");
            environment.setProperty("DB_PASSWORD", "configured-password");
            assertEquals("jdbc:postgresql://external:5432/configured",
                    environment.getProperty("spring.datasource.url"));
            assertEquals("configured-user", environment.getProperty("spring.datasource.username"));
            assertEquals("configured-password", environment.getProperty("spring.datasource.password"));
            assertEquals("validate", environment.getProperty("spring.jpa.hibernate.ddl-auto"));
        }
    }

    @Test
    void unavailablePostgresqlFailsWithoutEmbeddedFallback() {
        assertThrows(Exception.class, () -> new SpringApplicationBuilder(EcospeakApplication.class)
                .web(WebApplicationType.NONE).profiles("local").run(
                        "--spring.datasource.url=jdbc:postgresql://127.0.0.1:1/unavailable_test?connectTimeout=1",
                        "--spring.datasource.hikari.connection-timeout=250", "--openai.api-key=test"));
        assertThrows(ClassNotFoundException.class, () -> Class.forName("org.h2.Driver"));
    }

    @Test
    void invalidCredentialsFailStartup() throws Exception {
        try (var database = new TestDatabase()) {
            var failure = assertThrows(Exception.class, () -> new SpringApplicationBuilder(EcospeakApplication.class)
                    .web(WebApplicationType.NONE).profiles("local").run(
                            "--spring.datasource.url=" + database.url(),
                            "--spring.datasource.username=nonexistent_ecospeak_test_user",
                            "--spring.datasource.password=invalid",
                            "--spring.datasource.hikari.connection-timeout=250", "--openai.api-key=test"));
            Throwable cause = failure;
            while (cause.getCause() != null) {
                cause = cause.getCause();
            }
            assertTrue(cause.getMessage().contains("authentication failed"));
        }
    }
}
