package com.depottextile.identity.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class DemoPropertiesTest {

    private static final String LONGEST_PASSWORD = "p".repeat(72);

    private final ApplicationContextRunner demoProfile = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(Demo.class)
            .withPropertyValues("spring.profiles.active=demo");

    @Test
    void passwordAndPinAreEmptyWhenTheEnvironmentGivesNone() {
        demoProfile.run(context -> {
            DemoProperties properties = context.getBean(DemoProperties.class);
            assertThat(properties.password()).isEmpty();
            assertThat(properties.pin()).isEmpty();
            assertThat(properties.hasPin()).isFalse();
        });
    }

    @Test
    void takesThePasswordAndThePinOfTheEnvironment() {
        demoProfile.withPropertyValues("DEMO_PASSWORD=a-long-enough-value", "DEMO_PIN=4821").run(context -> {
            DemoProperties properties = context.getBean(DemoProperties.class);
            assertThat(properties.password()).isEqualTo("a-long-enough-value");
            assertThat(properties.pin()).isEqualTo("4821");
            assertThat(properties.hasPin()).isTrue();
        });
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "         "})
    void refusesAMissingOrBlankPassword(String password) {
        assertThatThrownBy(() -> new DemoProperties(password, null).requireUsable())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DEMO_PASSWORD");
    }

    @Test
    void refusesAPasswordUnderEightCharactersWithoutRepeatingIt() {
        assertThatThrownBy(() -> new DemoProperties("7-chars", null).requireUsable())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DEMO_PASSWORD")
                .hasMessageNotContaining("7-chars");
        assertThatCode(() -> new DemoProperties("8-chars!", null).requireUsable()).doesNotThrowAnyException();
    }

    @Test
    void refusesAPasswordLongerThanWhatTheHashAccepts() {
        assertThatCode(() -> new DemoProperties(LONGEST_PASSWORD, null).requireUsable()).doesNotThrowAnyException();
        assertThatThrownBy(() -> new DemoProperties(LONGEST_PASSWORD + "p", null).requireUsable())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DEMO_PASSWORD");
        assertThatThrownBy(() -> new DemoProperties("é".repeat(37), null).requireUsable())
                .isInstanceOf(IllegalStateException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"123", "12a4", "123456789", " 1234"})
    void refusesAPinThatIsNotFourToEightDigitsWithoutRepeatingIt(String pin) {
        assertThatThrownBy(() -> new DemoProperties("a-long-enough-value", pin).requireUsable())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DEMO_PIN")
                .hasMessageNotContaining(pin);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1234", "12345678"})
    void acceptsAPinOfFourToEightDigits(String pin) {
        assertThatCode(() -> new DemoProperties("a-long-enough-value", pin).requireUsable())
                .doesNotThrowAnyException();
    }

    @Test
    void neverShowsItsSecretsWhenPrinted() {
        assertThat(new DemoProperties("a-long-enough-value", "4821").toString())
                .doesNotContain("a-long-enough-value")
                .doesNotContain("4821");
    }

    @Test
    void saysThatItsSecretsAreHiddenWhenPrinted() {
        assertThat(new DemoProperties("a-long-enough-value", "4821")).hasToString("DemoProperties[secrets hidden]");
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(DemoProperties.class)
    static class Demo {
    }
}
