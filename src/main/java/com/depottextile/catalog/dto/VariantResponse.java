package com.depottextile.catalog.dto;

import java.util.UUID;

public record VariantResponse(UUID id, String sku, String size, String colour, String barcode, boolean active) {
}
