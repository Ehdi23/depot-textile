package com.depottextile.inventory.service;

import com.depottextile.identity.CurrentUser;
import com.depottextile.inventory.ReceptionCancelled;
import com.depottextile.inventory.ReceptionCreated;
import com.depottextile.inventory.ReceptionInvoiceReplaced;
import com.depottextile.inventory.dto.InvoiceLineRequest;
import com.depottextile.inventory.dto.InvoiceRequest;
import com.depottextile.inventory.dto.ReceptionRequest;
import com.depottextile.inventory.dto.ReceptionResponse;
import com.depottextile.inventory.dto.ReceptionSummaryResponse;
import com.depottextile.inventory.entity.Reception;
import com.depottextile.inventory.entity.ReceptionLine;
import com.depottextile.inventory.entity.ReceptionStatus;
import com.depottextile.inventory.mapper.ReceptionMapper;
import com.depottextile.inventory.repository.ReceptionRepository;
import com.depottextile.inventory.repository.ReceptionTotals;
import com.depottextile.shared.ConflictException;
import com.depottextile.shared.InvalidReferenceException;
import com.depottextile.shared.NotFoundException;
import com.depottextile.store.StoreDirectory;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class ReceptionService {

    private static final String NOT_FOUND = "inventory.reception.not-found";
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt");

    private final ReceptionRepository receptions;
    private final ReceptionCatalog catalog;
    private final ReceptionMapper mapper;
    private final StoreDirectory stores;
    private final CurrentUser currentUser;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transactions;
    private final Clock clock;

    public ReceptionResponse create(ReceptionRequest request) {
        try {
            return transactions.execute(status -> createOnce(request));
        } catch (DataIntegrityViolationException sentAtTheSameInstant) {
            // The other call inserted this request id first: its transaction is over, the answer is its reception.
            return transactions.execute(status -> catalog.view(
                    recorded(request).orElseThrow(() -> sentAtTheSameInstant)));
        }
    }

    @Transactional(readOnly = true)
    public Page<ReceptionSummaryResponse> list(UUID storeId, ReceptionStatus status, Pageable pageable) {
        Pageable newestFirst = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), NEWEST_FIRST);
        Page<Reception> page = receptions.findAll(filter(storeId, status), newestFirst);
        Map<UUID, ReceptionTotals> totals = page.isEmpty() ? Map.of()
                : receptions.totalsOf(page.map(Reception::getId).getContent()).stream()
                        .collect(Collectors.toMap(ReceptionTotals::getReceptionId, Function.identity()));
        return page.map(reception -> mapper.toSummary(reception, totals.get(reception.getId())));
    }

    @Transactional(readOnly = true)
    public ReceptionResponse get(UUID id) {
        return catalog.view(receptions.findById(id).orElseThrow(() -> new NotFoundException(NOT_FOUND)));
    }

    @Transactional
    public ReceptionResponse replaceInvoice(UUID id, InvoiceRequest request) {
        Reception reception = receptions.lock(id).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        reception.requireInvoiceReplaceable();
        catalog.requireBrands(request.lines().stream().map(InvoiceLineRequest::brandId).collect(Collectors.toSet()));
        catalog.requireCategories(request.lines().stream().map(InvoiceLineRequest::categoryId).toList());
        int linesBefore = reception.clearInvoice();
        for (InvoiceLineRequest line : request.lines()) {
            reception.add(new ReceptionLine(reception, line.brandId(), line.categoryId())
                    .invoiced(line.label(), line.quantity(), line.purchasePrice()));
        }
        receptions.flush();
        events.publishEvent(new ReceptionInvoiceReplaced(id, reception.getStoreId(), currentUser.id(),
                linesBefore, request.lines().size()));
        return catalog.view(reception);
    }

    @Transactional
    public ReceptionResponse cancel(UUID id) {
        Reception reception = receptions.lock(id).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        reception.cancel();
        events.publishEvent(new ReceptionCancelled(id, reception.getStoreId(), currentUser.id()));
        return catalog.view(reception);
    }

    private ReceptionResponse createOnce(ReceptionRequest request) {
        Optional<Reception> sentBefore = recorded(request);
        if (sentBefore.isPresent()) {
            return catalog.view(sentBefore.get());
        }
        if (stores.findStore(request.storeId()).isEmpty()) {
            throw new InvalidReferenceException("inventory.store.unknown");
        }
        UUID userId = currentUser.id();
        Reception reception = receptions.saveAndFlush(new Reception(
                request.requestId(), request.storeId(), request.label(), userId, clock.instant()));
        events.publishEvent(new ReceptionCreated(reception.getId(), reception.getStoreId(), userId,
                reception.getLabel()));
        return catalog.view(reception);
    }

    private Optional<Reception> recorded(ReceptionRequest request) {
        Optional<Reception> reception = receptions.findByRequestId(request.requestId());
        if (reception.isPresent() && !reception.get().isFor(request.storeId(), request.label())) {
            throw new ConflictException("inventory.reception.request-reused");
        }
        return reception;
    }

    private static Specification<Reception> filter(UUID storeId, ReceptionStatus status) {
        return (root, query, builder) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (storeId != null) {
                conditions.add(builder.equal(root.get("storeId"), storeId));
            }
            if (status != null) {
                conditions.add(builder.equal(root.get("status"), status));
            }
            return builder.and(conditions.toArray(Predicate[]::new));
        };
    }
}
