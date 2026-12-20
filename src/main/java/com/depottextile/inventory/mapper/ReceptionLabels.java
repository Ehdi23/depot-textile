package com.depottextile.inventory.mapper;

import com.depottextile.catalog.ProductLabel;
import com.depottextile.inventory.dto.NamedResponse;
import com.depottextile.inventory.entity.ReceptionPart;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

public record ReceptionLabels(
        Map<UUID, String> brands,
        Map<UUID, String> categories,
        Map<UUID, ProductLabel> products,
        boolean purchasePricesShown) {

    public ReceptionLabels {
        brands = Map.copyOf(brands);
        categories = Map.copyOf(categories);
        products = Map.copyOf(products);
    }

    public NamedResponse brand(UUID id) {
        return new NamedResponse(id, brands.get(id));
    }

    public NamedResponse category(UUID id) {
        return id == null ? null : new NamedResponse(id, categories.get(id));
    }

    public String productName(ReceptionPart part) {
        return part.isNewArticle() ? part.getProductName() : products.get(part.getProductId()).name();
    }

    public BigDecimal purchasePrice(BigDecimal price) {
        return purchasePricesShown ? price : null;
    }
}
