package com.depottextile.shared.persistence;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

@Configuration(proxyBeanMethods = false)
final class StartupProfileGuard {

    private StartupProfileGuard() {
    }

    /** Without one of these profiles Spring Boot starts on a database in memory, lost at the next stop. */
    @Bean
    static BeanFactoryPostProcessor requireKnownProfile(Environment environment) {
        if (!environment.acceptsProfiles(Profiles.of("local", "store"))) {
            throw new IllegalStateException("Start with the profile \"store\" in a shop or \"local\" for"
                    + " development: without one of them the data would only be kept in memory");
        }
        return beanFactory -> { };
    }
}
