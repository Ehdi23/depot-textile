package com.depottextile.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.depottextile.catalog.ProductVariants;
import com.depottextile.catalog.SellableVariant;
import com.depottextile.catalog.entity.Product;
import com.depottextile.catalog.entity.ProductVariant;
import com.depottextile.catalog.repository.ProductRepository;
import com.depottextile.catalog.repository.ProductVariantRepository;
import com.depottextile.shared.NotFoundException;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("local")
@Transactional
class ProductVariantsIT {

    @Autowired
    private ProductVariants productVariants;

    @Autowired
    private ProductRepository products;

    @Autowired
    private ProductVariantRepository variants;

    @Test
    void givesTheVariantThatAlreadyHasThisSizeAndColourWhateverTheCaseAndCreatesNone() {
        Product shirt = new Product("CH-001", "Chemise", new BigDecimal("100.00"), new BigDecimal("900.00"));
        ProductVariant red = shirt.addVariant("CH-001-M", "M", "Rouge");
        ProductVariant plain = shirt.addVariant("CH-001-00", null, null);
        plain.setActive(false);
        products.saveAndFlush(shirt);

        assertThat(productVariants.variantWith(shirt.getId(), " m ", "ROUGE").id()).isEqualTo(red.getId());
        SellableVariant withoutLabel = productVariants.variantWith(shirt.getId(), " ", null);

        assertThat(withoutLabel.id()).isEqualTo(plain.getId());
        assertThat(withoutLabel.active()).isFalse();
        assertThat(variants.count()).isEqualTo(2);
    }

    @Test
    void createsAnActiveVariantWithAGeneratedSkuAndNoBarcodeWhenTheProductHasNone() {
        Product shirt = new Product("CH-001", "Chemise", new BigDecimal("100.00"), new BigDecimal("900.00"));
        shirt.addVariant("CH-001-01", null, null);
        products.saveAndFlush(shirt);

        SellableVariant created = productVariants.variantWith(shirt.getId(), " L ", "Bleu");

        assertThat(created.id()).isNotNull();
        assertThat(created.productId()).isEqualTo(shirt.getId());
        assertThat(created.sku()).isEqualTo("CH-001-02");
        assertThat(created.size()).isEqualTo("L");
        assertThat(created.colour()).isEqualTo("Bleu");
        assertThat(created.barcode()).isNull();
        assertThat(created.active()).isTrue();
        assertThat(variants.findById(created.id())).isPresent();
        assertThat(productVariants.variantWith(shirt.getId(), "l", "bleu").id()).isEqualTo(created.id());
        assertThat(variants.count()).isEqualTo(2);
    }

    @Test
    void refusesAnUnknownProduct() {
        assertThatThrownBy(() -> productVariants.variantWith(UUID.randomUUID(), "M", null))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("catalog.product.not-found");
        assertThat(variants.count()).isZero();
    }
}
