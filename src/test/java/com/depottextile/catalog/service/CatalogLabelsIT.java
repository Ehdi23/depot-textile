package com.depottextile.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.depottextile.catalog.CatalogLabels;
import com.depottextile.catalog.NewProduct;
import com.depottextile.catalog.ProductLabel;
import com.depottextile.catalog.ProductVariants;
import com.depottextile.catalog.SellableVariant;
import com.depottextile.catalog.entity.Brand;
import com.depottextile.catalog.entity.Category;
import com.depottextile.catalog.entity.Product;
import com.depottextile.catalog.repository.BrandRepository;
import com.depottextile.catalog.repository.CategoryRepository;
import com.depottextile.catalog.repository.ProductRepository;
import com.depottextile.shared.InvalidReferenceException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("local")
@Transactional
class CatalogLabelsIT {

    @Autowired
    private CatalogLabels labels;

    @Autowired
    private ProductVariants productVariants;

    @Autowired
    private BrandRepository brands;

    @Autowired
    private CategoryRepository categories;

    @Autowired
    private ProductRepository products;

    @Test
    void namesTheBrandsCategoriesAndProductsItKnowsAndLeavesTheOthersOut() {
        Brand zara = brands.saveAndFlush(new Brand("Zara"));
        brands.saveAndFlush(new Brand("Mango"));
        Category shirts = categories.saveAndFlush(new Category("Chemises"));
        categories.saveAndFlush(new Category("Pantalons"));
        Product polo = new Product("PO-1", "Polo", new BigDecimal("100.00"), new BigDecimal("900.00"));
        Product old = new Product("PO-2", "Ancien", new BigDecimal("100.00"), new BigDecimal("900.00"));
        old.setActive(false);
        products.saveAllAndFlush(List.of(polo, old));
        UUID unknown = UUID.randomUUID();

        assertThat(labels.brandNames(Set.of(zara.getId(), unknown))).containsOnlyKeys(zara.getId())
                .containsEntry(zara.getId(), "Zara");
        assertThat(labels.categoryNames(Set.of(shirts.getId(), unknown))).containsOnlyKeys(shirts.getId())
                .containsEntry(shirts.getId(), "Chemises");
        assertThat(labels.products(Set.of(polo.getId(), old.getId(), unknown)))
                .containsOnlyKeys(polo.getId(), old.getId())
                .containsEntry(polo.getId(), new ProductLabel(polo.getId(), "Polo", true))
                .containsEntry(old.getId(), new ProductLabel(old.getId(), "Ancien", false));
        assertThat(labels.brandNames(Set.of())).isEmpty();
        assertThat(labels.categoryNames(Set.of())).isEmpty();
        assertThat(labels.products(Set.of())).isEmpty();
    }

    @Test
    void createsAnActiveProductWithoutVariantWhoseVariantsAreAskedOneByOne() {
        Brand zara = brands.saveAndFlush(new Brand("Zara"));
        Category shirts = categories.saveAndFlush(new Category("Chemises"));

        UUID id = productVariants.newProduct(new NewProduct("Polo", zara.getId(), shirts.getId(),
                new BigDecimal("850.00"), new BigDecimal("2000.00")));
        UUID plain = productVariants.newProduct(new NewProduct("Sac", null, null,
                BigDecimal.ZERO, new BigDecimal("500.00")));

        Product polo = products.findWithVariantsById(id).orElseThrow();
        assertThat(polo.getReference()).matches("P-\\d{6}");
        assertThat(polo.getName()).isEqualTo("Polo");
        assertThat(polo.getBrand().getId()).isEqualTo(zara.getId());
        assertThat(polo.getCategory().getId()).isEqualTo(shirts.getId());
        assertThat(polo.getPurchasePrice()).isEqualByComparingTo("850.00");
        assertThat(polo.getSalePrice()).isEqualByComparingTo("2000.00");
        assertThat(polo.getAlertThreshold()).isZero();
        assertThat(polo.isActive()).isTrue();
        assertThat(polo.getVariants()).isEmpty();
        Product bag = products.findWithVariantsById(plain).orElseThrow();
        assertThat(bag.getBrand()).isNull();
        assertThat(bag.getCategory()).isNull();
        assertThat(bag.getReference()).isNotEqualTo(polo.getReference());
        SellableVariant medium = productVariants.variantWith(id, "M", "Bleu");
        assertThat(medium.sku()).isEqualTo(polo.getReference() + "-01");
        assertThat(medium.productId()).isEqualTo(id);
        assertThat(medium.salePrice()).isEqualByComparingTo("2000.00");
        assertThat(medium.active()).isTrue();
    }

    @Test
    void refusesANewProductOfAnUnknownBrandOrCategory() {
        assertThatThrownBy(() -> productVariants.newProduct(new NewProduct("Polo", UUID.randomUUID(), null,
                BigDecimal.ZERO, BigDecimal.ONE))).isInstanceOf(InvalidReferenceException.class)
                .hasMessage("catalog.brand.unknown");
        assertThatThrownBy(() -> productVariants.newProduct(new NewProduct("Polo", null, UUID.randomUUID(),
                BigDecimal.ZERO, BigDecimal.ONE))).isInstanceOf(InvalidReferenceException.class)
                .hasMessage("catalog.category.unknown");
        assertThat(products.count()).isZero();
    }
}
