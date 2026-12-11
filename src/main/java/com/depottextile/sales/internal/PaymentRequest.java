package com.depottextile.sales.internal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;

record PaymentRequest(
        @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal cashReceived,
        @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal cardAmount) {

    PaymentRequest {
        cashReceived = cashReceived == null ? BigDecimal.ZERO : cashReceived;
        cardAmount = cardAmount == null ? BigDecimal.ZERO : cardAmount;
    }
}
