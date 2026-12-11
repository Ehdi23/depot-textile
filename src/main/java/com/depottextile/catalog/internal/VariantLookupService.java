package com.depottextile.catalog.internal;

import com.depottextile.shared.NotFoundException;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class VariantLookupService {

    private final ProductVariantRepository variants;
    private final CatalogMapper mapper;

    SellableVariantResponse byId(UUID id) {
        return sellable(variants.findWithProductById(id));
    }

    SellableVariantResponse byBarcode(String barcode) {
        return sellable(variants.findByBarcode(barcode));
    }

    SellableVariantResponse bySku(String sku) {
        return sellable(variants.findBySku(sku));
    }

    private SellableVariantResponse sellable(Optional<ProductVariant> variant) {
        return variant.map(mapper::toSellable)
                .orElseThrow(() -> new NotFoundException("catalog.variant.unknown-code"));
    }
}
