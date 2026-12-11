package com.depottextile.catalog.internal;

import java.util.UUID;

record VariantResponse(UUID id, String sku, String size, String colour, String barcode, boolean active) {
}
