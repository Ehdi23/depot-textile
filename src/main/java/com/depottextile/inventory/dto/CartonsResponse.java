package com.depottextile.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record CartonsResponse(
        int count,
        @Schema(description = "0 as long as an invoice line has received no carton")
        int piecesPerCarton) {
}
