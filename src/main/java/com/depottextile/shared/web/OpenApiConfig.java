package com.depottextile.shared.web;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MapSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.tags.Tag;
import java.util.Comparator;
import java.util.List;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.method.HandlerMethod;

@Configuration
class OpenApiConfig {

    private static final String BEARER = "bearer";
    private static final String PROBLEM = "ProblemDetail";
    private static final String PROBLEM_JSON = "application/problem+json";
    private static final List<String> SECTIONS = List.of("Authentication", "User", "Store", "Category", "Brand",
            "Product", "Variant lookup", "Stock", "Reception", "Cash session", "Sale", "Audit journal");

    @Bean
    OpenAPI openApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("depot-textile API")
                        .version("1")
                        .description("Point of sale and stock of a shop. Log in with POST /api/auth/login, "
                                + "copy the accessToken of the answer, then paste it in Authorize."))
                .components(new Components()
                        .addSecuritySchemes(BEARER, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme(BEARER)
                                .bearerFormat("JWT"))
                        .addSchemas(PROBLEM, problemSchema()))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }

    @Bean
    OpenApiCustomizer sectionsInTheOrderOfUse() {
        return openApi -> {
            if (openApi.getTags() != null) {
                openApi.getTags().sort(Comparator.comparingInt(OpenApiConfig::rank));
            }
        };
    }

    @Bean
    OperationCustomizer documentedRefusals() {
        return (operation, handler) -> {
            documentInputAndAccessRefusals(operation);
            documentDataRefusals(operation, handler);
            operation.getResponses().forEach((status, response) -> {
                if (status.startsWith("4")) {
                    response.setContent(problemContent());
                }
            });
            return operation;
        };
    }

    private static void documentInputAndAccessRefusals(Operation operation) {
        boolean hasParameters = operation.getParameters() != null;
        if (operation.getRequestBody() != null || hasParameters) {
            refusal(operation, "400", "The request is malformed or a field is invalid");
        }
        if (!isPublic(operation)) {
            refusal(operation, "401", "The token is missing, expired or not signed by this installation");
            refusal(operation, "403", "The role of the caller does not allow this");
        }
        if (hasParameters && operation.getParameters().stream().anyMatch(OpenApiConfig::isInThePath)) {
            refusal(operation, "404", "The resource does not exist");
        }
    }

    private static void documentDataRefusals(Operation operation, HandlerMethod handler) {
        if (isPublic(operation) || !changesData(handler)) {
            return;
        }
        refusal(operation, "409", "The current state of the data forbids this");
        if (operation.getRequestBody() != null) {
            refusal(operation, "422", "The request refers to something that does not exist");
        }
    }

    private static boolean isInThePath(Parameter parameter) {
        return "path".equals(parameter.getIn());
    }

    static int rank(Tag tag) {
        int index = SECTIONS.indexOf(tag.getName());
        return index < 0 ? SECTIONS.size() : index;
    }

    private static boolean isPublic(Operation operation) {
        return operation.getSecurity() != null && operation.getSecurity().isEmpty();
    }

    private static boolean changesData(HandlerMethod handler) {
        return handler.hasMethodAnnotation(PostMapping.class)
                || handler.hasMethodAnnotation(PutMapping.class)
                || handler.hasMethodAnnotation(DeleteMapping.class);
    }

    private static void refusal(Operation operation, String status, String description) {
        if (!operation.getResponses().containsKey(status)) {
            operation.getResponses().addApiResponse(status, new ApiResponse().description(description));
        }
    }

    private static Content problemContent() {
        Schema<?> reference = new Schema<>().$ref("#/components/schemas/" + PROBLEM);
        return new Content().addMediaType(PROBLEM_JSON, new MediaType().schema(reference));
    }

    private static Schema<?> problemSchema() {
        return new ObjectSchema()
                .description("Refusal, as RFC 9457 problem details. The detail is a message in French.")
                .addProperty("title", new StringSchema().example("Conflict"))
                .addProperty("status", new IntegerSchema().example(HttpStatus.CONFLICT.value()))
                .addProperty("detail", new StringSchema()
                        .example("Stock insuffisant : 1 disponible(s) dans cette boutique."))
                .addProperty("errors", new MapSchema()
                        .additionalProperties(new StringSchema())
                        .description("Present on a validation failure: the message of each invalid field"));
    }
}
