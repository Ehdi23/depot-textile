package com.depottextile.inventory.service;

import com.depottextile.catalog.CatalogLabels;
import com.depottextile.catalog.ProductLabel;
import com.depottextile.identity.CallerRights;
import com.depottextile.identity.Role;
import com.depottextile.inventory.dto.ReceptionResponse;
import com.depottextile.inventory.entity.Reception;
import com.depottextile.inventory.entity.ReceptionLine;
import com.depottextile.inventory.entity.ReceptionPart;
import com.depottextile.inventory.mapper.ReceptionLabels;
import com.depottextile.inventory.mapper.ReceptionMapper;
import com.depottextile.shared.ConflictException;
import com.depottextile.shared.InvalidReferenceException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ReceptionCatalog {

    private final CatalogLabels catalog;
    private final CallerRights rights;
    private final ReceptionMapper mapper;

    public ReceptionResponse view(Reception reception) {
        List<ReceptionLine> lines = reception.getLines();
        Set<UUID> brands = lines.stream().map(ReceptionLine::getBrandId).collect(Collectors.toSet());
        Set<UUID> categories = lines.stream().map(ReceptionLine::getCategoryId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<UUID> products = lines.stream().flatMap(line -> line.getParts().stream())
                .map(ReceptionPart::getProductId).filter(Objects::nonNull).collect(Collectors.toSet());
        return mapper.toResponse(reception, new ReceptionLabels(catalog.brandNames(brands),
                catalog.categoryNames(categories), catalog.products(products), rights.atLeast(Role.MANAGER)));
    }

    public void requireBrands(Set<UUID> brandIds) {
        if (!catalog.brandNames(brandIds).keySet().containsAll(brandIds)) {
            throw new InvalidReferenceException("inventory.reception.brand-unknown");
        }
    }

    public void requireCategories(Collection<UUID> categoryIdsOrNull) {
        Set<UUID> categoryIds = categoryIdsOrNull.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (!catalog.categoryNames(categoryIds).keySet().containsAll(categoryIds)) {
            throw new InvalidReferenceException("inventory.reception.category-unknown");
        }
    }

    public void requireActiveProducts(Set<UUID> productIds) {
        Map<UUID, ProductLabel> known = catalog.products(productIds);
        for (UUID productId : productIds) {
            ProductLabel product = known.get(productId);
            if (product == null) {
                throw new InvalidReferenceException("inventory.reception.product-unknown");
            }
            if (!product.active()) {
                throw new ConflictException("inventory.reception.product-inactive", product.name());
            }
        }
    }
}
