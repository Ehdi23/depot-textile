package com.depottextile.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

@Schema(example = "{\"lines\": [{\"label\": \"T-SHIRTS ZARA\", "
        + "\"brandId\": \"30000000-0000-0000-0000-000000000001\", \"quantity\": 48, \"purchasePrice\": 850.00}]}")
public record InvoiceRequest(
        @NotNull @Size(max = 200) List<@Valid @NotNull InvoiceLineRequest> lines) {

    public InvoiceRequest {
        lines = lines == null ? null : List.copyOf(lines);
    }
}
