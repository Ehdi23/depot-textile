package com.depottextile.cash.dto;

import com.depottextile.cash.entity.CashMovementType;
import com.depottextile.shared.Texts;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

@Schema(example = "{\"requestId\": \"7b0e6a52-5c5e-4a57-9d0c-3f1f1c2a9e11\", \"type\": \"CASH_OUT\", "
        + "\"amount\": 800.00, \"reason\": \"Achat de sacs\"}")
public record CashMovementRequest(
        @NotNull UUID requestId,
        @NotNull CashMovementType type,
        @NotNull @Positive @Digits(integer = 10, fraction = 2) BigDecimal amount,
        @NotBlank @Size(max = 300) String reason) {

    public CashMovementRequest {
        reason = Texts.trimToNull(reason);
    }
}
