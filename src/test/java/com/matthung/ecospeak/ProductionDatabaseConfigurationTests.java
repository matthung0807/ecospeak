package com.matthung.ecospeak;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.BeanInitializationException;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.env.MockEnvironment;

class ProductionDatabaseConfigurationTests {
    @Test
    void requiresEachProductionSetting() {
        for (String missing : new String[] {"DB_URL", "DB_USERNAME", "DB_PASSWORD"}) {
            var environment = new MockEnvironment();
            environment.setActiveProfiles("prod");
            for (String name : new String[] {"DB_URL", "DB_USERNAME", "DB_PASSWORD"}) {
                if (!name.equals(missing)) {
                    environment.setProperty(name, "configured");
                }
            }
            try (var context = new AnnotationConfigApplicationContext()) {
                context.setEnvironment(environment);
                context.register(ProductionDatabaseConfiguration.class);
                var failure = assertThrows(BeanInitializationException.class, context::refresh);
                assertTrue(failure.getMessage().contains(missing));
            }
        }
    }

    @Test
    void acceptsCompleteProductionSettings() {
        var environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        environment.setProperty("DB_URL", "jdbc:postgresql://localhost/database");
        environment.setProperty("DB_USERNAME", "user");
        environment.setProperty("DB_PASSWORD", "password");
        try (var context = new AnnotationConfigApplicationContext()) {
            context.setEnvironment(environment);
            context.register(ProductionDatabaseConfiguration.class);
            assertDoesNotThrow(context::refresh);
        }
    }
}
