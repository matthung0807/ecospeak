package com.matthung.ecospeak;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.test.context.ContextConfigurationAttributes;
import org.springframework.test.context.ContextCustomizer;
import org.springframework.test.context.ContextCustomizerFactory;
import org.springframework.test.context.MergedContextConfiguration;
import org.springframework.context.ConfigurableApplicationContext;

/** A distinct owned schema for every database-backed Spring test context. */
public class PostgresqlContextCustomizerFactory implements ContextCustomizerFactory {
    @Override
    public ContextCustomizer createContextCustomizer(Class<?> testClass,
            List<ContextConfigurationAttributes> attributes) {
        if (!AnnotatedElementUtils.hasAnnotation(testClass, SpringBootTest.class)) {
            return null;
        }
        return new DatabaseCustomizer(testClass);
    }

    private record DatabaseCustomizer(Class<?> testClass) implements ContextCustomizer {
        @Override
        public void customizeContext(ConfigurableApplicationContext context,
                MergedContextConfiguration configuration) {
            try {
                var database = new TestDatabase();
                var factory = (DefaultListableBeanFactory) context.getBeanFactory();
                factory.registerSingleton("ownedTestDatabase", database);
                factory.registerDisposableBean("ownedTestDatabase", database::close);
                TestPropertyValues.of(Map.of(
                        "spring.datasource.url", database.url(),
                        "spring.datasource.username", database.username(),
                        "spring.datasource.password", database.password(),
                        "DB_URL", database.url(), "DB_USERNAME", database.username(),
                        "DB_PASSWORD", database.password(), "openai.api-key",
                        "true".equals(System.getenv("ECOSPEAK_LIVE_AUDIO"))
                                ? System.getenv().getOrDefault("OPENAI_API_KEY", "test") : "test"))
                        .applyTo(context);
            } catch (java.sql.SQLException failure) {
                throw new IllegalStateException("Cannot connect to TEST_DB_URL; start Compose postgres-test."
                        + " Development DB_* settings are never used for tests.", failure);
            }
        }
    }
}
