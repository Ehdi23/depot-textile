package com.depottextile.catalog.service;

import com.depottextile.catalog.CatalogLabels;
import com.depottextile.catalog.ProductLabel;
import com.depottextile.catalog.entity.Brand;
import com.depottextile.catalog.entity.Category;
import com.depottextile.catalog.mapper.CatalogMapper;
import com.depottextile.catalog.repository.BrandRepository;
import com.depottextile.catalog.repository.CategoryRepository;
import com.depottextile.catalog.repository.ProductRepository;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CatalogLabelService implements CatalogLabels {

    private final BrandRepository brands;
    private final CategoryRepository categories;
    private final ProductRepository products;
    private final CatalogMapper mapper;

    @Override
    public Map<UUID, String> brandNames(Collection<UUID> brandIds) {
        return brands.findAllById(brandIds).stream().collect(Collectors.toMap(Brand::getId, Brand::getName));
    }

    @Override
    public Map<UUID, String> categoryNames(Collection<UUID> categoryIds) {
        return categories.findAllById(categoryIds).stream()
                .collect(Collectors.toMap(Category::getId, Category::getName));
    }

    @Override
    public Map<UUID, ProductLabel> products(Collection<UUID> productIds) {
        return products.findAllById(productIds).stream().map(mapper::toLabel)
                .collect(Collectors.toMap(ProductLabel::id, Function.identity()));
    }
}
