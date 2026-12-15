package com.depottextile.inventory.service;

import com.depottextile.catalog.ProductVariants;
import com.depottextile.catalog.SellableVariant;
import com.depottextile.catalog.VariantCatalog;
import com.depottextile.identity.CurrentUser;
import com.depottextile.inventory.StockChange;
import com.depottextile.inventory.StockLedger;
import com.depottextile.inventory.StockMovementType;
import com.depottextile.inventory.StockSplitRecorded;
import com.depottextile.inventory.dto.StockSplitPartRequest;
import com.depottextile.inventory.dto.StockSplitRequest;
import com.depottextile.inventory.dto.StockSplitResponse;
import com.depottextile.inventory.entity.StockSplit;
import com.depottextile.inventory.entity.StockSplitPart;
import com.depottextile.inventory.exception.InvalidStockSplitException;
import com.depottextile.inventory.mapper.StockMapper;
import com.depottextile.inventory.repository.StockSplitRepository;
import com.depottextile.shared.ConflictException;
import com.depottextile.shared.InvalidReferenceException;
import com.depottextile.store.StoreDirectory;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class StockSplitService {

    private static final String DOCUMENT_TYPE = "STOCK_SPLIT";

    private final StockSplitRepository splits;
    private final StockLedger ledger;
    private final StockMapper mapper;
    private final VariantCatalog catalog;
    private final ProductVariants variants;
    private final StoreDirectory stores;
    private final CurrentUser currentUser;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Transactional
    public StockSplitResponse split(StockSplitRequest request) {
        Optional<StockSplit> sentBefore = recorded(request);
        if (sentBefore.isPresent()) {
            return mapper.toResponse(sentBefore.get());
        }
        SellableVariant lot = lotOf(request);
        refuseUnusableParts(lot, request.parts());
        List<SellableVariant> targets = request.parts().stream()
                .map(part -> variants.variantWith(lot.productId(), part.size(), part.colour()))
                .toList();
        // The catalog locked the product: a repeat that raced with the first call is seen here.
        return recorded(request).map(mapper::toResponse).orElseGet(() -> record(request, targets));
    }

    private StockSplitResponse record(StockSplitRequest request, List<SellableVariant> targets) {
        UUID userId = currentUser.id();
        StockSplit split = splits.save(new StockSplit(
                request.requestId(), request.variantId(), request.storeId(), userId, clock.instant()));
        int taken = request.parts().stream().mapToInt(StockSplitPartRequest::quantity).sum();
        TreeMap<UUID, Integer> changes = new TreeMap<>();
        changes.put(request.variantId(), -taken);
        for (int index = 0; index < targets.size(); index++) {
            changes.put(targets.get(index).id(), request.parts().get(index).quantity());
        }
        // Levels are locked in the order of the variant identifiers, as a sale does: no deadlock.
        changes.replaceAll((variantId, quantity) -> ledger.apply(new StockChange(variantId, request.storeId(),
                quantity, StockMovementType.SPLIT, userId, DOCUMENT_TYPE, split.getId(), null)));
        int remaining = changes.get(request.variantId());
        split.leaves(remaining);
        for (int index = 0; index < targets.size(); index++) {
            SellableVariant target = targets.get(index);
            split.addPart(new StockSplitPart(
                    split, target, request.parts().get(index).quantity(), changes.get(target.id())));
        }
        events.publishEvent(new StockSplitRecorded(split.getId(), request.variantId(), request.storeId(),
                remaining + taken, remaining, userId));
        return mapper.toResponse(split);
    }

    private Optional<StockSplit> recorded(StockSplitRequest request) {
        Optional<StockSplit> split = splits.findByRequestId(request.requestId());
        if (split.isPresent() && !split.get().isOf(request.variantId(), request.storeId())) {
            throw new ConflictException("inventory.split.request-reused");
        }
        return split;
    }

    private SellableVariant lotOf(StockSplitRequest request) {
        if (stores.findStore(request.storeId()).isEmpty()) {
            throw new InvalidReferenceException("inventory.store.unknown");
        }
        return catalog.findById(request.variantId())
                .orElseThrow(() -> new InvalidReferenceException("inventory.variant.unknown"));
    }

    private static void refuseUnusableParts(SellableVariant lot, List<StockSplitPartRequest> parts) {
        Set<String> labels = new HashSet<>();
        String labelOfTheLot = label(lot.size(), lot.colour());
        for (StockSplitPartRequest part : parts) {
            if (part.size() == null && part.colour() == null) {
                throw new InvalidStockSplitException("inventory.split.part-without-label");
            }
            String label = label(part.size(), part.colour());
            if (!labels.add(label)) {
                throw new InvalidStockSplitException("inventory.split.duplicate-part");
            }
            if (labelOfTheLot.equals(label)) {
                throw new InvalidStockSplitException("inventory.split.part-is-the-lot");
            }
        }
    }

    private static String label(String size, String colour) {
        return lowerCase(size) + '\n' + lowerCase(colour);
    }

    private static String lowerCase(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT);
    }
}
