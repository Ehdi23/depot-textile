package com.depottextile.inventory.service;

import com.depottextile.inventory.dto.ReceptionResponse;
import com.depottextile.inventory.dto.SortingPartRequest;
import com.depottextile.inventory.dto.SortingRequest;
import com.depottextile.inventory.entity.Reception;
import com.depottextile.inventory.entity.ReceptionLine;
import com.depottextile.inventory.entity.ReceptionPart;
import com.depottextile.inventory.exception.InvalidReceptionException;
import com.depottextile.inventory.repository.ReceptionRepository;
import com.depottextile.shared.ConflictException;
import com.depottextile.shared.NotFoundException;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReceptionSortingService {

    private final ReceptionRepository receptions;
    private final ReceptionCatalog catalog;

    @Transactional
    public ReceptionResponse sort(UUID id, UUID lineId, SortingRequest request) {
        Reception reception = receptions.lock(id)
                .orElseThrow(() -> new NotFoundException("inventory.reception.not-found"));
        reception.requireDraft();
        ReceptionLine line = reception.line(lineId);
        refuseUnusableSorting(line, request);
        line.sort(request.categoryId(), request.countedQuantity());
        request.parts().forEach(part -> line.add(partOf(line, part)));
        receptions.flush();
        return catalog.view(reception);
    }

    private void refuseUnusableSorting(ReceptionLine line, SortingRequest request) {
        refuseUnusableParts(request.parts());
        catalog.requireCategories(Collections.singleton(request.categoryId()));
        catalog.requireActiveProducts(request.parts().stream().map(SortingPartRequest::productId)
                .filter(Objects::nonNull).collect(Collectors.toSet()));
        int sorted = request.parts().stream().mapToInt(SortingPartRequest::quantity).sum();
        int received = line.realWhenCounted(request.countedQuantity());
        if (sorted > received) {
            throw new ConflictException("inventory.reception.sorted-too-much", sorted, received);
        }
    }

    private static void refuseUnusableParts(List<SortingPartRequest> parts) {
        Set<String> targets = new HashSet<>();
        for (SortingPartRequest part : parts) {
            if (part.productId() == null) {
                refuseIncompleteArticle(part);
            }
            if (!targets.add(target(part))) {
                throw new InvalidReceptionException("inventory.reception.duplicate-part");
            }
        }
    }

    private static void refuseIncompleteArticle(SortingPartRequest part) {
        if (part.productName() == null) {
            throw new InvalidReceptionException("inventory.reception.part-without-article");
        }
        if (part.salePrice() == null) {
            throw new InvalidReceptionException("inventory.reception.part-without-sale-price");
        }
    }

    private static ReceptionPart partOf(ReceptionLine line, SortingPartRequest part) {
        ReceptionPart sorted = new ReceptionPart(line, part.productId(), part.size(), part.colour(), part.quantity());
        return part.productId() == null
                ? sorted.named(part.productName(), part.purchasePrice(), part.salePrice())
                : sorted;
    }

    private static String target(SortingPartRequest part) {
        String article = part.productId() != null
                ? "product " + part.productId()
                : "new " + lowerCase(part.productName());
        return article + '\n' + lowerCase(part.size()) + '\n' + lowerCase(part.colour());
    }

    private static String lowerCase(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT);
    }
}
