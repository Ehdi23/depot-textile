package com.depottextile.catalog.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.depottextile.catalog.entity.Brand;
import com.depottextile.catalog.entity.Category;
import com.depottextile.catalog.entity.Product;
import com.depottextile.catalog.entity.ProductVariant;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * Checks the catalog tables and their mapping on H2, the engine of the shops: what the database
 * must refuse, and the lookups the register relies on.
 */
@SpringBootTest
@ActiveProfiles("local")
@Transactional
class CatalogPersistenceIT {

    @Autowired
    private ProductRepository products;

    @Autowired
    private ProductVariantRepository variants;

    @Autowired
    private CategoryRepository categories;

    @Autowired
    private BrandRepository brands;

    @Autowired
    private EntityManager entityManager;

    @Test
    void savesProductWithItsVariantsCategoryAndBrand() {
        Product product = tShirt("TS-001");
        product.setCategory(categories.save(new Category("T-shirts")));
        product.setBrand(brands.save(new Brand("Atlas")));
        product.addVariant("TS-001-M-BLK", "M", "Noir").setBarcode("6130000000017");
        product.addVariant("TS-001-L-BLK", "L", "Noir");
        products.saveAndFlush(product);
        entityManager.clear();

        Product reloaded = products.findByReference("TS-001").orElseThrow();

        assertThat(reloaded.getName()).isEqualTo("T-shirt coton");
        assertThat(reloaded.getPurchasePrice()).isEqualByComparingTo("800.00");
        assertThat(reloaded.getSalePrice()).isEqualByComparingTo("1500.00");
        assertThat(reloaded.getAlertThreshold()).isEqualTo(3);
        assertThat(reloaded.isActive()).isTrue();
        assertThat(reloaded.getCategory().getName()).isEqualTo("T-shirts");
        assertThat(reloaded.getBrand().getName()).isEqualTo("Atlas");
        assertThat(reloaded.getVariants())
                .extracting(ProductVariant::getSku, ProductVariant::getSize, ProductVariant::getColour)
                .containsExactlyInAnyOrder(
                        tuple("TS-001-M-BLK", "M", "Noir"),
                        tuple("TS-001-L-BLK", "L", "Noir"));
    }

    @Test
    void recordsWhenProductWasCreated() {
        Product product = products.saveAndFlush(tShirt("TS-002"));

        assertThat(product.getId()).isNotNull();
        assertThat(product.getCreatedAt()).isNotNull();
        assertThat(product.getUpdatedAt()).isNotNull();
    }

    @Test
    void findsVariantByBarcodeForScanAtTheRegister() {
        Product product = tShirt("TS-003");
        ProductVariant variant = product.addVariant("TS-003-M-BLK", "M", "Noir");
        variant.setBarcode("6130000000031");
        products.saveAndFlush(product);
        entityManager.clear();

        assertThat(variants.findByBarcode("6130000000031"))
                .get()
                .extracting(ProductVariant::getId)
                .isEqualTo(variant.getId());
        assertThat(variants.findByBarcode("0000000000000")).isEmpty();
    }

    @Test
    void findsVariantByItsIdentifierForQrCodeScan() {
        Product product = tShirt("TS-004");
        ProductVariant variant = product.addVariant("TS-004-M-BLK", "M", "Noir");
        products.saveAndFlush(product);
        entityManager.clear();

        ProductVariant scanned = variants.findById(variant.getId()).orElseThrow();

        assertThat(scanned.getSku()).isEqualTo("TS-004-M-BLK");
        assertThat(scanned.getProduct().getReference()).isEqualTo("TS-004");
    }

    @Test
    void findsVariantBySku() {
        Product product = tShirt("TS-005");
        product.addVariant("TS-005-M-BLK", "M", "Noir");
        products.saveAndFlush(product);
        entityManager.clear();

        assertThat(variants.findBySku("TS-005-M-BLK")).isPresent();
    }

    @Test
    void acceptsVariantWithoutSizeOrColourForArticleWithoutVariants() {
        Product product = tShirt("BAG-001");
        product.addVariant("BAG-001", null, null);

        products.saveAndFlush(product);

        assertThat(variants.findBySku("BAG-001")).isPresent();
    }

    @Test
    void rejectsTwoProductsWithSameReference() {
        products.saveAndFlush(tShirt("TS-006"));

        assertThatThrownBy(() -> products.saveAndFlush(tShirt("TS-006")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsSameBarcodeOnTwoVariants() {
        Product product = tShirt("TS-007");
        product.addVariant("TS-007-M-BLK", "M", "Noir").setBarcode("6130000000079");
        product.addVariant("TS-007-L-BLK", "L", "Noir").setBarcode("6130000000079");

        assertThatThrownBy(() -> products.saveAndFlush(product))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsSameSkuOnTwoVariants() {
        Product product = tShirt("TS-008");
        product.addVariant("TS-008-M-BLK", "M", "Noir");
        product.addVariant("TS-008-M-BLK", "L", "Noir");

        assertThatThrownBy(() -> products.saveAndFlush(product))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsSameSizeAndColourTwiceForOneProduct() {
        Product product = tShirt("TS-009");
        product.addVariant("TS-009-A", "M", "Noir");
        product.addVariant("TS-009-B", "M", "Noir");

        assertThatThrownBy(() -> products.saveAndFlush(product))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsNegativeSalePrice() {
        Product product = new Product("TS-010", "T-shirt coton", new BigDecimal("800.00"), new BigDecimal("-1.00"));

        assertThatThrownBy(() -> products.saveAndFlush(product))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsNegativePurchasePrice() {
        Product product = new Product("TS-011", "T-shirt coton", new BigDecimal("-0.01"), new BigDecimal("1500.00"));

        assertThatThrownBy(() -> products.saveAndFlush(product))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsNegativeAlertThreshold() {
        Product product = tShirt("TS-012");
        product.setAlertThreshold(-1);

        assertThatThrownBy(() -> products.saveAndFlush(product))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsTwoCategoriesWithSameName() {
        categories.saveAndFlush(new Category("Pantalons"));

        assertThatThrownBy(() -> categories.saveAndFlush(new Category("Pantalons")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsTwoBrandsWithSameName() {
        brands.saveAndFlush(new Brand("Sahara"));

        assertThatThrownBy(() -> brands.saveAndFlush(new Brand("Sahara")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static Product tShirt(String reference) {
        Product product = new Product(reference, "T-shirt coton", new BigDecimal("800.00"), new BigDecimal("1500.00"));
        product.setAlertThreshold(3);
        return product;
    }
}
