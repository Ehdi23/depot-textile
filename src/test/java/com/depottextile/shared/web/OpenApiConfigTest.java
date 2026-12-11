package com.depottextile.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.oas.models.tags.Tag;
import org.junit.jupiter.api.Test;

class OpenApiConfigTest {

    @Test
    void aSectionNobodyPlacedComesAfterTheKnownOnes() {
        assertThat(OpenApiConfig.rank(new Tag().name("Authentication"))).isZero();
        assertThat(OpenApiConfig.rank(new Tag().name("Something new")))
                .isGreaterThan(OpenApiConfig.rank(new Tag().name("Sale")));
    }
}
