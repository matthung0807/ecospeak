package com.matthung.ecospeak;

import org.springframework.beans.factory.BeanInitializationException;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
@Profile({"prod", "local-auth"})
public class ProductionDatabaseConfiguration {
    @Bean
    static BeanFactoryPostProcessor requireProductionDatabaseSettings(Environment environment) {
        return beanFactory -> {
            for (String name : new String[] {"DB_URL", "DB_USERNAME", "DB_PASSWORD"}) {
                String value = environment.getProperty(name);
                if (value == null || value.isBlank()) {
                    throw new BeanInitializationException(name + " is required in a PostgreSQL profile");
                }
            }
        };
    }
}
