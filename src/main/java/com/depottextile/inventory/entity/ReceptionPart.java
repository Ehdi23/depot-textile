package com.depottextile.inventory.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "reception_part")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReceptionPart {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Getter(AccessLevel.NONE)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "line_id", nullable = false, updatable = false)
    private ReceptionLine line;

    @Column(name = "part_no", nullable = false, updatable = false)
    private int partNo;

    @Column(name = "product_id", updatable = false)
    private UUID productId;

    @Column(name = "product_name", updatable = false, length = 200)
    private String productName;

    @Column(updatable = false, length = 30)
    private String size;

    @Column(updatable = false, length = 50)
    private String colour;

    @Column(name = "purchase_price", updatable = false, precision = 12, scale = 2)
    private BigDecimal purchasePrice;

    @Column(name = "sale_price", updatable = false, precision = 12, scale = 2)
    private BigDecimal salePrice;

    @Column(nullable = false, updatable = false)
    private int quantity;

    public ReceptionPart(ReceptionLine line, UUID productId, String size, String colour, int quantity) {
        this.line = line;
        this.partNo = line.getParts().size() + 1;
        this.productId = productId;
        this.size = size;
        this.colour = colour;
        this.quantity = quantity;
    }

    public ReceptionPart named(String name, BigDecimal purchase, BigDecimal sale) {
        this.productName = name;
        this.purchasePrice = Money.of(purchase != null ? purchase : line.getPurchasePrice());
        this.salePrice = Money.of(sale);
        return this;
    }

    public boolean isNewArticle() {
        return productId == null;
    }

    public UUID brandId() {
        return line.getBrandId();
    }

    public UUID categoryId() {
        return line.getCategoryId();
    }

    public String newArticle() {
        return line.getBrandId() + "\n" + productName.toLowerCase(Locale.ROOT);
    }
}
