package com.depottextile.inventory.entity;

import com.depottextile.shared.ConflictException;
import com.depottextile.shared.NotFoundException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "reception")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Reception {

    public static final int MAX_LINES = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "request_id", nullable = false, updatable = false, unique = true)
    private UUID requestId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(nullable = false, updatable = false, length = 100)
    private String label;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReceptionStatus status = ReceptionStatus.DRAFT;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "validated_at")
    private Instant validatedAt;

    @OneToMany(mappedBy = "reception", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNo")
    private final List<ReceptionLine> lines = new ArrayList<>();

    public Reception(UUID requestId, UUID storeId, String label, UUID userId, Instant createdAt) {
        this.requestId = requestId;
        this.storeId = storeId;
        this.label = label;
        this.userId = userId;
        this.createdAt = createdAt.truncatedTo(ChronoUnit.MICROS);
    }

    public boolean isFor(UUID otherStoreId, String otherLabel) {
        return storeId.equals(otherStoreId) && label.equals(otherLabel);
    }

    public boolean isInvoiced() {
        return lines.stream().anyMatch(ReceptionLine::isInvoice);
    }

    public void requireDraft() {
        if (status != ReceptionStatus.DRAFT) {
            throw new ConflictException("inventory.reception.not-draft");
        }
    }

    public void requireInvoiceReplaceable() {
        requireDraft();
        if (lines.stream().anyMatch(line -> line.isInvoice() && line.isInUse())) {
            throw new ConflictException("inventory.reception.invoice-in-use");
        }
    }

    public int clearInvoice() {
        int before = lines.size();
        lines.removeIf(ReceptionLine::isInvoice);
        return before - lines.size();
    }

    public void add(ReceptionLine line) {
        if (lines.size() >= MAX_LINES) {
            throw new ConflictException("inventory.reception.too-many-lines", MAX_LINES);
        }
        lines.add(line);
    }

    public int nextLineNo() {
        return lines.stream().mapToInt(ReceptionLine::getLineNo).max().orElse(0) + 1;
    }

    public ReceptionLine line(UUID lineId) {
        return lines.stream().filter(line -> line.getId().equals(lineId)).findFirst()
                .orElseThrow(() -> new NotFoundException("inventory.reception.line-not-found"));
    }

    public Optional<ReceptionLine> lineHolding(String code) {
        return lines.stream().filter(line -> line.holds(code)).findFirst();
    }

    public Optional<ReceptionLine> invoiceLineFor(UUID brandId, UUID categoryId) {
        return lines.stream().filter(line -> line.isInvoice() && line.accepts(brandId, categoryId)).findFirst();
    }

    public void remove(ReceptionLine line) {
        lines.remove(line);
    }

    public void validate(Instant at) {
        status = ReceptionStatus.VALIDATED;
        validatedAt = at.truncatedTo(ChronoUnit.MICROS);
    }

    public void requireValidatable() {
        requireDraft();
        if (lines.isEmpty()) {
            throw new ConflictException("inventory.reception.empty");
        }
        if (!lines.stream().allMatch(ReceptionLine::isFullySorted)) {
            throw new ConflictException("inventory.reception.not-sorted");
        }
    }

    public void cancel() {
        requireDraft();
        status = ReceptionStatus.CANCELLED;
    }

    public List<ReceptionLine> getLines() {
        return List.copyOf(lines);
    }
}
