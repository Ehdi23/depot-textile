package com.depottextile.sales.service;

import com.depottextile.cash.CashDesk;
import com.depottextile.catalog.SellableVariant;
import com.depottextile.catalog.VariantCatalog;
import com.depottextile.identity.CurrentUser;
import com.depottextile.identity.UserDirectory;
import com.depottextile.inventory.InsufficientStockException;
import com.depottextile.inventory.StockChange;
import com.depottextile.inventory.StockLedger;
import com.depottextile.inventory.StockMovementType;
import com.depottextile.sales.SaleCompleted;
import com.depottextile.sales.dto.HeldSaleResponse;
import com.depottextile.sales.dto.HoldRequest;
import com.depottextile.sales.dto.LineRequest;
import com.depottextile.sales.dto.OpenSaleRequest;
import com.depottextile.sales.dto.PaymentRequest;
import com.depottextile.sales.dto.QuantityRequest;
import com.depottextile.sales.dto.ReceiptResponse;
import com.depottextile.sales.dto.ResumeRequest;
import com.depottextile.sales.dto.SaleResponse;
import com.depottextile.sales.entity.Sale;
import com.depottextile.sales.entity.SaleCompletion;
import com.depottextile.sales.entity.SaleLine;
import com.depottextile.sales.entity.SaleScan;
import com.depottextile.sales.entity.SaleStatus;
import com.depottextile.sales.mapper.SaleMapper;
import com.depottextile.sales.repository.SaleRepository;
import com.depottextile.sales.repository.SaleScanRepository;
import com.depottextile.shared.ConflictException;
import com.depottextile.shared.InvalidReferenceException;
import com.depottextile.shared.NotFoundException;
import com.depottextile.store.RegisterInfo;
import com.depottextile.store.StoreDirectory;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class SaleService {

    private static final String STOCK_DOCUMENT_TYPE = "SALE";
    private static final Sort OLDEST_FIRST = Sort.by("createdAt");

    private final SaleRepository sales;
    private final SaleScanRepository scans;
    private final SaleMapper mapper;
    private final VariantCatalog catalog;
    private final StoreDirectory stores;
    private final StockLedger stock;
    private final CashDesk cash;
    private final UserDirectory users;
    private final CurrentUser currentUser;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public SaleResponse open(OpenSaleRequest request) {
        RegisterInfo register = stores.findRegister(request.registerId())
                .orElseThrow(() -> new InvalidReferenceException("sales.register.unknown"));
        if (!register.active() || !register.store().active()) {
            throw new ConflictException("sales.register.inactive");
        }
        cash.requireOpenSession(register.id());
        UUID cashierId = currentUser.id();
        Sale sale = sales.findEmptyOpenSales(register.id(), cashierId).stream().findFirst()
                .orElseGet(() -> sales.saveAndFlush(
                        new Sale(register.id(), register.store().id(), cashierId, clock.instant())));
        return response(sale);
    }

    @Transactional(readOnly = true)
    public SaleResponse get(UUID id) {
        return response(find(id));
    }

    @Transactional(readOnly = true)
    public Page<HeldSaleResponse> held(UUID storeId, UUID registerId, Pageable pageable) {
        Pageable oldestFirst = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), OLDEST_FIRST);
        Page<Sale> page = registerId == null
                ? sales.findByStoreIdAndStatus(storeId, SaleStatus.HELD, oldestFirst)
                : sales.findHeldOnRegister(storeId, registerId, oldestFirst);
        return page.map(mapper::toHeld);
    }

    public SaleResponse addLine(UUID id, LineRequest request) {
        Sale sale = find(id);
        sale.requireOpen();
        Optional<SaleScan> alreadyAdded = scans.findById(request.requestId());
        if (alreadyAdded.isPresent()) {
            return response(sameSale(alreadyAdded.get(), sale));
        }
        SellableVariant variant = catalog.findByScan(request.scan())
                .orElseThrow(() -> new NotFoundException("sales.article.unknown"));
        if (!variant.active()) {
            throw new ConflictException("sales.article.inactive");
        }
        refuseWhenStockIsShort(sale, variant.id(), sale.quantityOf(variant.id()) + request.quantity());
        sale.addLine(variant, request.quantity());
        scans.save(new SaleScan(request.requestId(), sale.getId(), clock.instant()));
        return response(sales.saveAndFlush(sale));
    }

    public SaleResponse changeQuantity(UUID id, UUID lineId, QuantityRequest request) {
        Sale sale = find(id);
        sale.requireOpen();
        refuseWhenStockIsShort(sale, sale.line(lineId).getVariantId(), request.quantity());
        sale.changeQuantity(lineId, request.quantity());
        return response(sale);
    }

    public SaleResponse removeLine(UUID id, UUID lineId) {
        Sale sale = find(id);
        sale.removeLine(lineId);
        return response(sales.saveAndFlush(sale));
    }

    public SaleResponse hold(UUID id, HoldRequest request) {
        Sale sale = find(id);
        cash.lockOpenSession(sale.getRegisterId());
        sale.hold(request == null ? null : request.label());
        return response(sale);
    }

    public SaleResponse resume(UUID id, ResumeRequest request) {
        Sale sale = find(id);
        sale.resumeOn(request.registerId());
        return response(sale);
    }

    public SaleResponse abandon(UUID id) {
        Sale sale = find(id);
        sale.abandon();
        return response(sale);
    }

    public SaleResponse pay(UUID id, PaymentRequest request) {
        Sale sale = find(id);
        sale.requirePayableWith(request.cashReceived(), request.cardAmount());
        cash.requireOpenSession(sale.getRegisterId());
        UUID cashierId = currentUser.id();
        takeFromStock(sale, cashierId);
        UUID sessionId = cash.recordSale(sale.getRegisterId(), sale.getTotal().subtract(request.cardAmount()),
                request.cardAmount());
        String number = String.format("V-%08d", sales.nextNumber());
        sale.complete(new SaleCompletion(number, cashierId, sessionId, clock.instant()),
                request.cashReceived(), request.cardAmount());
        events.publishEvent(new SaleCompleted(sale.getId(), number, sale.getStoreId(), sale.getRegisterId(),
                cashierId, sale.getTotal(), sale.getTotal().subtract(sale.getCardAmount()), sale.getCardAmount(),
                sale.getCompletedAt()));
        return response(sale);
    }

    @Transactional(readOnly = true)
    public ReceiptResponse receipt(UUID id) {
        Sale sale = find(id);
        if (sale.getStatus() != SaleStatus.COMPLETED) {
            throw new ConflictException("sales.sale.not-completed");
        }
        RegisterInfo register = stores.findRegister(sale.getRegisterId()).orElseThrow();
        return mapper.toReceipt(sale, register, users.displayNameOf(sale.getCashierId()).orElse(null));
    }

    private static Sale sameSale(SaleScan scan, Sale sale) {
        if (!scan.getSaleId().equals(sale.getId())) {
            throw new ConflictException("sales.scan.request-reused");
        }
        return sale;
    }

    private void takeFromStock(Sale sale, UUID cashierId) {
        List<SaleLine> inLockOrder = sale.getLines().stream()
                .sorted(Comparator.comparing(SaleLine::getVariantId))
                .toList();
        for (SaleLine line : inLockOrder) {
            stock.apply(new StockChange(line.getVariantId(), sale.getStoreId(), -line.getQuantity(),
                    StockMovementType.SALE, cashierId, STOCK_DOCUMENT_TYPE, sale.getId(), null));
        }
    }

    private void refuseWhenStockIsShort(Sale sale, UUID variantId, int wanted) {
        int available = stock.quantityOf(variantId, sale.getStoreId());
        if (available < wanted) {
            throw new InsufficientStockException(available);
        }
    }

    private SaleResponse response(Sale sale) {
        boolean unpaid = sale.getStatus() == SaleStatus.OPEN || sale.getStatus() == SaleStatus.HELD;
        Set<UUID> shortOfStock = !unpaid ? Set.of() : sale.getLines().stream()
                .filter(line -> stock.quantityOf(line.getVariantId(), sale.getStoreId()) < line.getQuantity())
                .map(SaleLine::getVariantId)
                .collect(Collectors.toSet());
        return mapper.toResponse(sale, shortOfStock);
    }

    private Sale find(UUID id) {
        return sales.findWithLinesById(id).orElseThrow(() -> new NotFoundException("sales.sale.not-found"));
    }
}
