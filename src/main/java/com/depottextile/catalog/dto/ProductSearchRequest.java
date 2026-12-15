package com.depottextile.catalog.dto;

import io.swagger.v3.oas.annotations.Parameter;
import java.util.UUID;

public record ProductSearchRequest(
        @Parameter(description = "Text contained in the name or the reference, whatever the case, "
                + "or the exact barcode or SKU of one of the variants. Blank means no text filter.")
        String q,
        @Parameter(description = "Only the products of this category")
        UUID categoryId,
        @Parameter(description = "Only the products of this brand")
        UUID brandId,
        @Parameter(description = "Only the active (true) or the deactivated (false) products; absent means all")
        Boolean active) {
}
