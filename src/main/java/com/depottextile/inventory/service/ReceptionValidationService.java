package com.depottextile.inventory.service;

import com.depottextile.catalog.NewProduct;
import com.depottextile.catalog.ProductVariants;
import com.depottextile.identity.CurrentUser;
import com.depottextile.inventory.ReceptionValidated;
import com.depottextile.inventory.StockChange;
import com.depottextile.inventory.StockLedger;
import com.depottextile.inventory.StockMovementType;
import com.depottextile.inventory.dto.ReceptionResponse;
import com.depottextile.inventory.entity.Reception;
import com.depottextile.inventory.entity.ReceptionPart;
import com.depottextile.inventory.repository.ReceptionRepository;
import com.depottextile.shared.ConflictException;
import com.depottextile.shared.NotFoundException;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReceptionValidationService {

    private static final String DOCUMENT_TYPE = "RECEPTION";

    private final ReceptionRepository receptions;
    private final ReceptionCatalog catalog;
    private final ProductVariants variants;
    private final StockLedger ledger;
    private final CurrentUser currentUser;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Transactional
    public ReceptionResponse validate(UUID id) {
        Reception reception = receptions.lock(id)
                .orElseThrow(() -> new NotFoundException("inventory.reception.not-found"));
        reception.requireValidatable();
        List<ReceptionPart> parts = reception.getLines().stream().flatMap(line -> line.getParts().stream()).toList();
        UUID userId = currentUser.id();
        int pieces = 0;
        // Levels are locked in the order of the variant identifiers, as a sale does: no deadlock.
        for (Received received : received(parts)) {
            ledger.apply(new StockChange(received.variantId(), reception.getStoreId(), received.quantity(),
                    StockMovementType.RECEPTION, userId, DOCUMENT_TYPE, id, null));
            pieces += received.quantity();
        }
        reception.validate(clock.instant());
        events.publishEvent(new ReceptionValidated(id, reception.getStoreId(), userId, pieces));
        return catalog.view(reception);
    }

    private List<Received> received(List<ReceptionPart> parts) {
        List<ReceptionPart> newParts = parts.stream().filter(ReceptionPart::isNewArticle).toList();
        // Products are locked in the order of their identifiers; the new ones are known to this call only.
        List<ReceptionPart> knownParts = parts.stream().filter(part -> !part.isNewArticle())
                .sorted(Comparator.comparing(ReceptionPart::getProductId)).toList();
        Map<String, UUID> created = createArticles(newParts);
        catalog.requireActiveProducts(knownParts.stream().map(ReceptionPart::getProductId).collect(Collectors.toSet()));
        List<Received> received = new ArrayList<>();
        newParts.forEach(part -> received.add(receive(created.get(part.newArticle()), part)));
        knownParts.forEach(part -> received.add(receive(part.getProductId(), part)));
        received.sort(Comparator.comparing(Received::variantId));
        return received;
    }

    private Received receive(UUID productId, ReceptionPart part) {
        return new Received(variants.variantWith(productId, part.getSize(), part.getColour()).id(), part.getQuantity());
    }

    private Map<String, UUID> createArticles(List<ReceptionPart> newParts) {
        Map<String, List<ReceptionPart>> articles = newParts.stream()
                .collect(Collectors.groupingBy(ReceptionPart::newArticle, LinkedHashMap::new, Collectors.toList()));
        articles.values().forEach(ReceptionValidationService::refuseSeveralSalePrices);
        Map<String, UUID> created = new HashMap<>();
        articles.forEach((article, sameArticle) -> created.put(article, variants.newProduct(describe(sameArticle))));
        return created;
    }

    private static void refuseSeveralSalePrices(List<ReceptionPart> sameArticle) {
        BigDecimal price = sameArticle.get(0).getSalePrice();
        if (sameArticle.stream().anyMatch(part -> part.getSalePrice().compareTo(price) != 0)) {
            throw new ConflictException("inventory.reception.sale-price-differs",
                    sameArticle.get(0).getProductName());
        }
    }

    private static NewProduct describe(List<ReceptionPart> sameArticle) {
        ReceptionPart first = sameArticle.get(0);
        UUID category = sameArticle.stream().map(ReceptionPart::categoryId).filter(Objects::nonNull)
                .findFirst().orElse(null);
        BigDecimal purchasePrice = sameArticle.stream().map(ReceptionPart::getPurchasePrice).filter(Objects::nonNull)
                .findFirst().orElse(BigDecimal.ZERO);
        return new NewProduct(first.getProductName(), first.brandId(), category, purchasePrice, first.getSalePrice());
    }

    private record Received(UUID variantId, int quantity) {
    }
}
