package com.depottextile.identity.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class DemoPropertiesTest {

    private final ApplicationContextRunner demoProfile = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(Demo.class)
            .withPropertyValues("spring.profiles.active=demo");

    @Test
    void refusesToStartWithoutAPassword() {
        demoProfile.run(context -> assertThat(context).hasFailed());
    }

    @Test
    void refusesAPasswordThatIsTooShort() {
        demoProfile.withPropertyValues("DEMO_PASSWORD=short").run(context -> assertThat(context).hasFailed());
    }

    @Test
    void startsWithThePasswordOfTheEnvironment() {
        demoProfile.withPropertyValues("DEMO_PASSWORD=a-long-enough-value").run(context ->
                assertThat(context.getBean(DemoProperties.class).password()).isEqualTo("a-long-enough-value"));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(DemoProperties.class)
    static class Demo {
    }
}
