package com.depottextile.inventory.entity;

import com.depottextile.catalog.SellableVariant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "stock_split_part")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockSplitPart {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Getter(AccessLevel.NONE)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "split_id", nullable = false, updatable = false)
    private StockSplit split;

    @Column(name = "line_no", nullable = false, updatable = false)
    private int lineNo;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private UUID variantId;

    @Column(updatable = false, length = 30)
    private String size;

    @Column(updatable = false, length = 50)
    private String colour;

    @Column(nullable = false, updatable = false)
    private int quantity;

    @Column(name = "quantity_after", nullable = false, updatable = false)
    private int quantityAfter;

    public StockSplitPart(StockSplit split, SellableVariant target, int quantity, int quantityAfter) {
        this.split = split;
        this.lineNo = split.getParts().size() + 1;
        this.variantId = target.id();
        this.size = target.size();
        this.colour = target.colour();
        this.quantity = quantity;
        this.quantityAfter = quantityAfter;
    }
}
