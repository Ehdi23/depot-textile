package com.depottextile.sales.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;

@Schema(example = "{\"cashReceived\": 2000.00, \"cardAmount\": 0}")
public record PaymentRequest(
        @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal cashReceived,
        @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal cardAmount) {

    public PaymentRequest {
        cashReceived = cashReceived == null ? BigDecimal.ZERO : cashReceived;
        cardAmount = cardAmount == null ? BigDecimal.ZERO : cardAmount;
    }
}
