package com.depottextile.catalog;

import java.math.BigDecimal;
import java.util.UUID;

public record NewProduct(String name, UUID brandId, UUID categoryId, BigDecimal purchasePrice, BigDecimal salePrice) {
}
