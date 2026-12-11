package com.depottextile.shared.persistence;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

@Configuration(proxyBeanMethods = false)
@Profile("demo")
final class DemoProfileGuard {

    private DemoProfileGuard() {
    }

    /** Runs before any bean exists, so before Liquibase could write demo rows in a database that is kept. */
    @Bean
    static BeanFactoryPostProcessor refuseDemoInAShop(Environment environment) {
        if (environment.acceptsProfiles(Profiles.of("store"))) {
            throw new IllegalStateException("The demo profile must never be active with the store profile");
        }
        if (!environment.getProperty("spring.datasource.url", "").startsWith("jdbc:h2:mem:")) {
            throw new IllegalStateException(
                    "The demo profile only runs on a database in memory: its sample data must never be kept");
        }
        return beanFactory -> { };
    }
}
