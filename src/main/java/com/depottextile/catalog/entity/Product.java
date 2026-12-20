package com.depottextile.catalog.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * An article of the catalog. Prices and the alert threshold are defined here and shared by its
 * variants; what is sold and stocked is always a {@link ProductVariant}.
 */
@Entity
@Table(name = "product")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Version
    private long version;

    @Column(name = "request_id", updatable = false, unique = true)
    private UUID requestId;

    @Column(nullable = false, unique = true, length = 50)
    private String reference;

    @Setter
    @Column(nullable = false, length = 200)
    private String name;

    @Setter
    @Column(length = 2000)
    private String description;

    @Setter
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    @Setter
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "brand_id")
    private Brand brand;

    @Setter
    @Column(name = "purchase_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal purchasePrice;

    @Setter
    @Column(name = "sale_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal salePrice;

    /** Stock level under which a variant of this product appears in the alerts. */
    @Setter
    @Column(name = "alert_threshold", nullable = false)
    private int alertThreshold;

    @Setter
    @Column(name = "photo_path", length = 500)
    private String photoPath;

    @Setter
    @Column(nullable = false)
    private boolean active = true;

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    private final List<ProductVariant> variants = new ArrayList<>();

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Product(String reference, String name, BigDecimal purchasePrice, BigDecimal salePrice) {
        this.reference = reference;
        this.name = name;
        this.purchasePrice = purchasePrice;
        this.salePrice = salePrice;
    }

    public Product createdBy(UUID creationRequestId) {
        this.requestId = creationRequestId;
        return this;
    }

    /** An article without sizes or colours has a single variant whose size and colour are null. */
    public ProductVariant addVariant(String sku, String size, String colour) {
        ProductVariant variant = new ProductVariant(this, sku, size, colour, null);
        variants.add(variant);
        return variant;
    }

    public boolean hasVariant(String size, String colour) {
        return variantWith(size, colour).isPresent();
    }

    public Optional<ProductVariant> variantWith(String size, String colour) {
        return variants.stream().filter(variant -> variant.isSameCombination(size, colour)).findFirst();
    }

    public boolean hasVariantOtherThan(ProductVariant relabelled, String size, String colour) {
        return variants.stream()
                .filter(variant -> !variant.getId().equals(relabelled.getId()))
                .anyMatch(variant -> variant.isSameCombination(size, colour));
    }

    public List<ProductVariant> getVariants() {
        return variants.stream().sorted(Comparator.comparing(ProductVariant::getSku)).toList();
    }
}
