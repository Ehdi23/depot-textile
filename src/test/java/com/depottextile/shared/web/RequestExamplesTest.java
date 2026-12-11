package com.depottextile.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** The example shown in the documentation of a request must be a request the API accepts. */
class RequestExamplesTest {

    private static final JsonMapper STRICT = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();
    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    static Stream<Class<?>> requestsWithAnExample() {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Schema.class));
        List<Class<?>> requests = scanner.findCandidateComponents("com.depottextile").stream()
                .<Class<?>>map(candidate -> load(candidate.getBeanClassName()))
                .filter(type -> !type.getAnnotation(Schema.class).example().isEmpty())
                .toList();
        assertThat(requests).hasSizeGreaterThanOrEqualTo(20);
        return requests.stream();
    }

    @ParameterizedTest
    @MethodSource("requestsWithAnExample")
    void exampleIsARequestThatPassesValidation(Class<?> request) {
        Object example = STRICT.readValue(request.getAnnotation(Schema.class).example(), request);

        assertThat(VALIDATOR.validate(example)).isEmpty();
    }

    private static Class<?> load(String name) {
        try {
            return Class.forName(name);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }
}
