package com.depottextile.catalog.service;

import com.depottextile.catalog.dto.ProductSearchRequest;
import com.depottextile.catalog.entity.Product;
import com.depottextile.catalog.entity.ProductVariant;
import com.depottextile.shared.Texts;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

final class ProductSearch {

    private static final char ESCAPE = '\\';
    private static final String ID = "id";

    private ProductSearch() {
    }

    static Specification<Product> matching(ProductSearchRequest search) {
        String text = Texts.trimToNull(search.q());
        return (root, query, builder) -> {
            List<Predicate> conditions = exactFilters(search, root, builder);
            if (text != null) {
                conditions.add(builder.or(contains(text, root, builder),
                        root.get(ID).in(ownersOfVariant(text, query.subquery(UUID.class), builder))));
            }
            return builder.and(conditions.toArray(Predicate[]::new));
        };
    }

    private static List<Predicate> exactFilters(
            ProductSearchRequest search, Root<Product> root, CriteriaBuilder builder) {
        List<Predicate> conditions = new ArrayList<>();
        if (search.categoryId() != null) {
            conditions.add(builder.equal(root.get("category").get(ID), search.categoryId()));
        }
        if (search.brandId() != null) {
            conditions.add(builder.equal(root.get("brand").get(ID), search.brandId()));
        }
        if (search.active() != null) {
            conditions.add(builder.equal(root.get("active"), search.active()));
        }
        return conditions;
    }

    private static Predicate contains(String text, Root<Product> root, CriteriaBuilder builder) {
        String pattern = "%" + escaped(text.toLowerCase(Locale.ROOT)) + "%";
        return builder.or(
                builder.like(builder.lower(root.get("name")), pattern, ESCAPE),
                builder.like(builder.lower(root.get("reference")), pattern, ESCAPE));
    }

    /** Barcode and SKU are compared whole, so that the lookup uses their unique index. */
    private static Subquery<UUID> ownersOfVariant(String code, Subquery<UUID> owners, CriteriaBuilder builder) {
        Root<ProductVariant> variant = owners.from(ProductVariant.class);
        return owners.select(variant.get("product").get(ID)).where(
                builder.or(builder.equal(variant.get("barcode"), code), builder.equal(variant.get("sku"), code)));
    }

    private static String escaped(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
