package com.depottextile.inventory.entity;

import com.depottextile.shared.ConflictException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;

@Entity
@Table(name = "reception_line")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReceptionLine {

    public static final int MAX_CARTONS = 1000;
    private static final int BATCH = 100;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Getter(AccessLevel.NONE)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reception_id", nullable = false, updatable = false)
    private Reception reception;

    @Column(name = "line_no", nullable = false, updatable = false)
    private int lineNo;

    @Column(name = "brand_id", nullable = false, updatable = false)
    private UUID brandId;

    @Column(name = "category_id")
    private UUID categoryId;

    @Column(name = "invoice_label", updatable = false, length = 200)
    private String invoiceLabel;

    @Column(name = "expected_quantity", updatable = false)
    private Integer expectedQuantity;

    @Column(name = "purchase_price", updatable = false, precision = 12, scale = 2)
    private BigDecimal purchasePrice;

    @Column(name = "carton_count", nullable = false)
    private int cartonCount;

    @Column(name = "pieces_per_carton", nullable = false)
    private int piecesPerCarton;

    @Column(name = "counted_quantity")
    private Integer countedQuantity;

    @Getter(AccessLevel.NONE)
    @ElementCollection
    @CollectionTable(name = "reception_carton", joinColumns = @JoinColumn(name = "line_id"))
    @OrderColumn(name = "carton_no")
    @BatchSize(size = BATCH)
    private final List<ReceptionCarton> cartons = new ArrayList<>();

    @OneToMany(mappedBy = "line", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("partNo")
    @BatchSize(size = BATCH)
    private final List<ReceptionPart> parts = new ArrayList<>();

    public ReceptionLine(Reception reception, UUID brandId, UUID categoryId) {
        this.reception = reception;
        this.lineNo = reception.nextLineNo();
        this.brandId = brandId;
        this.categoryId = categoryId;
    }

    public ReceptionLine invoiced(String label, int quantity, BigDecimal price) {
        this.invoiceLabel = label;
        this.expectedQuantity = quantity;
        this.purchasePrice = Money.of(price);
        return this;
    }

    public boolean isInvoice() {
        return expectedQuantity != null;
    }

    public boolean isInUse() {
        return cartonCount > 0 || !parts.isEmpty();
    }

    public boolean holds(String code) {
        return cartons.stream().anyMatch(carton -> carton.getCode().equals(code));
    }

    public boolean accepts(UUID otherBrandId, UUID otherCategoryId) {
        return brandId.equals(otherBrandId)
                && (categoryId == null || otherCategoryId == null || categoryId.equals(otherCategoryId));
    }

    public void take(String code, UUID categoryOfTheCarton, int pieces) {
        boolean firstCarton = cartonCount == 0;
        oneMoreCarton();
        if (firstCarton) {
            piecesPerCarton = pieces;
        }
        if (categoryId == null) {
            categoryId = categoryOfTheCarton;
        }
        cartons.add(new ReceptionCarton(reception.getId(), code));
    }

    public void oneMoreCarton() {
        if (cartonCount >= MAX_CARTONS) {
            throw new ConflictException("inventory.reception.too-many-cartons", MAX_CARTONS);
        }
        cartonCount++;
    }

    public void changeCartons(int count, int pieces) {
        cartonCount = count;
        piecesPerCarton = pieces;
        if (count == 0) {
            cartons.clear();
        }
    }

    public void sort(UUID category, Integer counted) {
        categoryId = category;
        countedQuantity = counted;
        parts.clear();
    }

    public void add(ReceptionPart part) {
        parts.add(part);
    }

    public int realWhenCounted(Integer counted) {
        if (counted != null) {
            return counted;
        }
        return cartonCount > 0 ? cartonCount * piecesPerCarton : getAnnounced();
    }

    public int getAnnounced() {
        return expectedQuantity != null ? expectedQuantity : cartonCount * piecesPerCarton;
    }

    public int getReal() {
        return realWhenCounted(countedQuantity);
    }

    public int getGap() {
        return getReal() - getAnnounced();
    }

    public int getSorted() {
        return parts.stream().mapToInt(ReceptionPart::getQuantity).sum();
    }

    public boolean isFullySorted() {
        return getSorted() == getReal();
    }

    public List<String> getCartonCodes() {
        return cartons.stream().map(ReceptionCarton::getCode).toList();
    }

    public List<ReceptionPart> getParts() {
        return List.copyOf(parts);
    }
}
