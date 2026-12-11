package com.depottextile.shared.persistence;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
@Profile("store")
final class StoreDatabaseGuard {

    private static final String PASSWORD = "spring.datasource.password";

    private StoreDatabaseGuard() {
    }

    /** Spring binds an unresolved placeholder as its own text: a password anyone could read. */
    @Bean
    static BeanFactoryPostProcessor requireDatabasePassword(Environment environment) {
        if (isMissing(environment)) {
            throw new IllegalStateException(
                    "A shop needs a database password: set DB_PASSWORD before starting with the store profile");
        }
        return beanFactory -> { };
    }

    private static boolean isMissing(Environment environment) {
        try {
            String password = environment.getProperty(PASSWORD);
            return password == null || password.isBlank();
        } catch (IllegalArgumentException unresolvedPlaceholder) {
            return true;
        }
    }
}
