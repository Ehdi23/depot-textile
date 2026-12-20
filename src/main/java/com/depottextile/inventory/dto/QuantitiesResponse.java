package com.depottextile.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Computed by the server at each reading, never stored")
public record QuantitiesResponse(
        @Schema(description = "Invoice quantity when the line has one, else cartons x pieces per carton")
        int announced,
        @Schema(description = "Quantity counted by hand when there is one, else cartons x pieces per carton "
                + "when a carton was received, else the announced quantity")
        int real,
        @Schema(description = "real - announced; stays readable once the reception is validated")
        int gap,
        @Schema(description = "Sum of the parts; the line is sorted when it equals the real quantity")
        int sorted) {
}
