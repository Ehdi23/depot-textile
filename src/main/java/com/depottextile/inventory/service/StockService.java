package com.depottextile.inventory.service;

import com.depottextile.catalog.VariantCatalog;
import com.depottextile.identity.CurrentUser;
import com.depottextile.inventory.InsufficientStockException;
import com.depottextile.inventory.StockChange;
import com.depottextile.inventory.StockCorrected;
import com.depottextile.inventory.StockLedger;
import com.depottextile.inventory.StockMovementType;
import com.depottextile.inventory.dto.ProductStockResponse;
import com.depottextile.inventory.dto.StockCorrectionRequest;
import com.depottextile.inventory.dto.StockLevelResponse;
import com.depottextile.inventory.dto.StockMovementResponse;
import com.depottextile.inventory.dto.VariantStockResponse;
import com.depottextile.inventory.entity.StockLevel;
import com.depottextile.inventory.entity.StockMovement;
import com.depottextile.inventory.exception.InvalidStockQueryException;
import com.depottextile.inventory.mapper.StockMapper;
import com.depottextile.inventory.repository.StockLevelRepository;
import com.depottextile.inventory.repository.StockMovementRepository;
import com.depottextile.shared.InvalidReferenceException;
import com.depottextile.store.StoreDirectory;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StockService implements StockLedger {

    private static final int MAX_PRODUCTS = 200;

    private final StockLevelRepository levels;
    private final StockMovementRepository movements;
    private final StockMapper mapper;
    private final VariantCatalog catalog;
    private final StoreDirectory stores;
    private final CurrentUser currentUser;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Override
    @Transactional
    public int apply(StockChange change) {
        return applyTo(lockedLevel(change.variantId(), change.storeId()), change);
    }

    @Override
    public int quantityOf(UUID variantId, UUID storeId) {
        return levels.findByVariantIdAndStoreId(variantId, storeId).map(StockLevel::getQuantity).orElse(0);
    }

    @Transactional
    public StockLevelResponse correct(StockCorrectionRequest request) {
        if (stores.findStore(request.storeId()).isEmpty()) {
            throw new InvalidReferenceException("inventory.store.unknown");
        }
        if (catalog.findById(request.variantId()).isEmpty()) {
            throw new InvalidReferenceException("inventory.variant.unknown");
        }
        StockLevel level = lockedLevel(request.variantId(), request.storeId());
        int difference = request.countedQuantity() - level.getQuantity();
        if (difference != 0) {
            applyTo(level, new StockChange(request.variantId(), request.storeId(), difference,
                    StockMovementType.CORRECTION, currentUser.id(), null, null, request.reason()));
            events.publishEvent(new StockCorrected(request.variantId(), request.storeId(),
                    request.countedQuantity() - difference, request.countedQuantity(), currentUser.id(),
                    request.reason()));
        }
        return mapper.toResponse(level);
    }

    public VariantStockResponse ofVariant(UUID variantId) {
        List<StockLevelResponse> perStore = levels.findByVariantId(variantId).stream()
                .map(mapper::toResponse)
                .toList();
        int total = perStore.stream().mapToInt(StockLevelResponse::quantity).sum();
        return new VariantStockResponse(variantId, total, perStore);
    }

    public Page<StockLevelResponse> ofStore(UUID storeId, Pageable pageable) {
        return levels.findByStoreId(storeId, pageable).map(mapper::toResponse);
    }

    public List<ProductStockResponse> ofProducts(UUID storeId, List<UUID> productIds) {
        if (productIds.isEmpty()) {
            throw new InvalidStockQueryException("inventory.products.none");
        }
        if (productIds.size() > MAX_PRODUCTS) {
            throw new InvalidStockQueryException("inventory.products.too-many", MAX_PRODUCTS);
        }
        Map<UUID, List<UUID>> variantsByProduct = catalog.activeVariantIdsByProduct(productIds);
        List<UUID> variantIds = variantsByProduct.values().stream().flatMap(List::stream).toList();
        Map<UUID, Integer> quantities = levels.findByStoreIdAndVariantIdIn(storeId, variantIds).stream()
                .collect(Collectors.toMap(StockLevel::getVariantId, StockLevel::getQuantity));
        return productIds.stream().distinct()
                .filter(variantsByProduct::containsKey)
                .map(productId -> stockOf(productId, variantsByProduct.get(productId), quantities))
                .toList();
    }

    private static ProductStockResponse stockOf(
            UUID productId, List<UUID> variantIds, Map<UUID, Integer> quantities) {
        List<Integer> stocks = variantIds.stream().map(variantId -> quantities.getOrDefault(variantId, 0)).toList();
        int total = stocks.stream().mapToInt(Integer::intValue).sum();
        int lowest = stocks.stream().mapToInt(Integer::intValue).min().orElse(0);
        return new ProductStockResponse(productId, total, lowest);
    }

    public Page<StockMovementResponse> movements(UUID variantId, UUID storeId, Pageable pageable) {
        Specification<StockMovement> filter = (root, query, builder) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (variantId != null) {
                conditions.add(builder.equal(root.get("variantId"), variantId));
            }
            if (storeId != null) {
                conditions.add(builder.equal(root.get("storeId"), storeId));
            }
            return builder.and(conditions.toArray(Predicate[]::new));
        };
        return movements.findAll(filter, pageable).map(mapper::toResponse);
    }

    private int applyTo(StockLevel level, StockChange change) {
        int after = level.getQuantity() + change.quantity();
        if (after < 0) {
            throw new InsufficientStockException(Math.max(level.getQuantity(), 0));
        }
        level.change(change.quantity());
        movements.save(new StockMovement(change, after, clock.instant()));
        return after;
    }

    private StockLevel lockedLevel(UUID variantId, UUID storeId) {
        return levels.lock(variantId, storeId)
                .orElseGet(() -> levels.saveAndFlush(new StockLevel(variantId, storeId)));
    }
}
