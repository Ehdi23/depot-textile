package com.depottextile.catalog;

import java.util.UUID;

public interface ProductVariants {

    SellableVariant variantWith(UUID productId, String size, String colour);

    UUID newProduct(NewProduct product);
}
