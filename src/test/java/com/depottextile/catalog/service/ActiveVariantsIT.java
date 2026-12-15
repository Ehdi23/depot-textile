package com.depottextile.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.depottextile.catalog.VariantCatalog;
import com.depottextile.catalog.entity.Product;
import com.depottextile.catalog.entity.ProductVariant;
import com.depottextile.catalog.repository.ProductRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("local")
@Transactional
class ActiveVariantsIT {

    @Autowired
    private VariantCatalog catalog;

    @Autowired
    private ProductRepository products;

    @Autowired
    private EntityManager entityManager;

    @Test
    void groupsTheActiveVariantsOfEachKnownProduct() {
        Product shirt = product("CH-001", "S", "M", "L");
        shirt.getVariants().get(1).setActive(false);
        products.saveAndFlush(shirt);
        Product retired = product("VE-001", "U");
        retired.getVariants().get(0).setActive(false);
        products.saveAndFlush(retired);
        Product bare = products.saveAndFlush(product("NU-001"));
        Product notAsked = products.saveAndFlush(product("XX-001", "U"));

        Map<UUID, List<UUID>> found = catalog.activeVariantIdsByProduct(
                List.of(shirt.getId(), retired.getId(), bare.getId(), UUID.randomUUID()));

        assertThat(found).containsOnlyKeys(shirt.getId(), retired.getId(), bare.getId());
        assertThat(found.get(shirt.getId())).containsExactlyInAnyOrder(
                shirt.getVariants().get(0).getId(), shirt.getVariants().get(2).getId());
        assertThat(found.get(retired.getId())).isEmpty();
        assertThat(found.get(bare.getId())).isEmpty();
        assertThat(found).doesNotContainKey(notAsked.getId());
    }

    @Test
    void readsTheVariantsOfManyProductsInOneQuery() {
        List<UUID> asked = List.of(
                products.saveAndFlush(product("CH-001", "S", "M")).getId(),
                products.saveAndFlush(product("VE-001", "U")).getId(),
                products.saveAndFlush(product("PA-001", "38", "40", "42")).getId());
        Statistics statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        entityManager.clear();
        statistics.clear();

        Map<UUID, List<UUID>> found = catalog.activeVariantIdsByProduct(asked);

        assertThat(found.values()).extracting(List::size).containsExactlyInAnyOrder(2, 1, 3);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
        statistics.setStatisticsEnabled(false);
    }

    @Test
    void answersNothingForNoProduct() {
        products.saveAndFlush(product("CH-001", "S"));

        assertThat(catalog.activeVariantIdsByProduct(List.of())).isEmpty();
    }

    private static Product product(String reference, String... sizes) {
        Product product = new Product(reference, "Article " + reference, new BigDecimal("100.00"),
                new BigDecimal("900.00"));
        for (String size : sizes) {
            ProductVariant variant = product.addVariant(reference + "-" + size, size, null);
            assertThat(variant.isActive()).isTrue();
        }
        return product;
    }
}
