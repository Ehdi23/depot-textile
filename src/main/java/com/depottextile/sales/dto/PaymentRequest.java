package com.depottextile.sales.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;

public record PaymentRequest(
        @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal cashReceived,
        @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal cardAmount) {

    public PaymentRequest {
        cashReceived = cashReceived == null ? BigDecimal.ZERO : cashReceived;
        cardAmount = cardAmount == null ? BigDecimal.ZERO : cardAmount;
    }
}
