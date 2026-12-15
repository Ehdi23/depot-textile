package com.depottextile.catalog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * One sellable combination of a product: the unit that is scanned, sold and stocked.
 * Its identifier is what a QR shelf label carries.
 */
@Entity
@Table(name = "product_variant")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductVariant {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Version
    private long version;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, updatable = false)
    private Product product;

    @Column(nullable = false, unique = true, length = 60)
    private String sku;

    @Column(length = 30)
    private String size;

    @Column(length = 50)
    private String colour;

    @Setter
    @Column(unique = true, length = 50)
    private String barcode;

    @Setter
    @Column(nullable = false)
    private boolean active = true;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public ProductVariant(Product product, String sku, String size, String colour, String barcode) {
        this.product = product;
        this.sku = sku;
        this.size = size;
        this.colour = colour;
        this.barcode = barcode;
    }

    public void relabel(String newSize, String newColour) {
        this.size = newSize;
        this.colour = newColour;
    }

    public boolean isSameCombination(String otherSize, String otherColour) {
        return sameIgnoringCase(size, otherSize) && sameIgnoringCase(colour, otherColour);
    }

    private static boolean sameIgnoringCase(String left, String right) {
        return left == null ? right == null : left.equalsIgnoreCase(right);
    }
}
