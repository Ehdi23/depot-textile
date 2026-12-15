package com.depottextile.catalog.service;

import com.depottextile.catalog.SellableVariant;
import com.depottextile.catalog.VariantCatalog;
import com.depottextile.catalog.mapper.CatalogMapper;
import com.depottextile.catalog.repository.ActiveVariantLink;
import com.depottextile.catalog.repository.ProductRepository;
import com.depottextile.catalog.repository.ProductVariantRepository;
import com.depottextile.shared.NotFoundException;
import com.depottextile.shared.Texts;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VariantLookupService implements VariantCatalog {

    private static final int UUID_LENGTH = 36;

    private final ProductVariantRepository variants;
    private final ProductRepository products;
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

    @Override
    public Map<UUID, List<UUID>> activeVariantIdsByProduct(Collection<UUID> productIds) {
        Map<UUID, List<UUID>> byProduct = new HashMap<>();
        for (ActiveVariantLink link : products.findActiveVariantLinks(productIds)) {
            List<UUID> variantIds = byProduct.computeIfAbsent(link.getProductId(), id -> new ArrayList<>());
            if (link.getVariantId() != null) {
                variantIds.add(link.getVariantId());
            }
        }
        return byProduct;
    }

    public SellableVariant byId(UUID id) {
        return known(findById(id));
    }

    public SellableVariant byBarcode(String barcode) {
        return known(variants.findByBarcode(barcode).map(mapper::toSellable));
    }

    public SellableVariant bySku(String sku) {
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
