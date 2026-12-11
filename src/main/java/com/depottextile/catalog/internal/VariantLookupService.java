package com.depottextile.catalog.internal;

import com.depottextile.catalog.SellableVariant;
import com.depottextile.catalog.VariantCatalog;
import com.depottextile.shared.NotFoundException;
import com.depottextile.shared.Texts;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class VariantLookupService implements VariantCatalog {

    private static final int UUID_LENGTH = 36;

    private final ProductVariantRepository variants;
    private final CatalogMapper mapper;

    @Override
    public Optional<SellableVariant> findById(UUID variantId) {
        return variants.findWithProductById(variantId).map(mapper::toSellable);
    }

    @Override
    public Optional<SellableVariant> findByScan(String code) {
        String text = Texts.trimToNull(code);
        if (text == null) {
            return Optional.empty();
        }
        return identifierIn(text).flatMap(variants::findWithProductById)
                .or(() -> variants.findByBarcode(text))
                .or(() -> variants.findBySku(text))
                .map(mapper::toSellable);
    }

    SellableVariant byId(UUID id) {
        return known(findById(id));
    }

    SellableVariant byBarcode(String barcode) {
        return known(variants.findByBarcode(barcode).map(mapper::toSellable));
    }

    SellableVariant bySku(String sku) {
        return known(variants.findBySku(sku).map(mapper::toSellable));
    }

    private static Optional<UUID> identifierIn(String text) {
        if (text.length() != UUID_LENGTH) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(text));
        } catch (IllegalArgumentException notAnIdentifier) {
            return Optional.empty();
        }
    }

    private static SellableVariant known(Optional<SellableVariant> variant) {
        return variant.orElseThrow(() -> new NotFoundException("catalog.variant.unknown-code"));
    }
}
