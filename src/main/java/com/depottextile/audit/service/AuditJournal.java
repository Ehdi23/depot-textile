package com.depottextile.audit.service;

import com.depottextile.audit.entity.AuditAction;
import com.depottextile.audit.entity.AuditEntry;
import com.depottextile.audit.repository.AuditEntryRepository;
import com.depottextile.cash.CashMovementRecorded;
import com.depottextile.cash.CashSessionClosed;
import com.depottextile.cash.CashSessionOpened;
import com.depottextile.catalog.ProductPriceChanged;
import com.depottextile.identity.AccountChanged;
import com.depottextile.identity.AccountLocked;
import com.depottextile.identity.CurrentUser;
import com.depottextile.identity.LoginFailed;
import com.depottextile.identity.LoginSucceeded;
import com.depottextile.inventory.ReceptionCancelled;
import com.depottextile.inventory.ReceptionCreated;
import com.depottextile.inventory.ReceptionInvoiceReplaced;
import com.depottextile.inventory.ReceptionValidated;
import com.depottextile.inventory.StockCorrected;
import com.depottextile.inventory.StockSplitRecorded;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Listens in the transaction of the action, never after it: a line that cannot be written cancels
 * the action. MANDATORY refuses an event published outside a transaction instead of tracing it
 * on its own.
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class AuditJournal {

    private static final String USER = "USER";
    private static final String VARIANT = "VARIANT";
    private static final String CASH_SESSION = "CASH_SESSION";
    private static final String RECEPTION = "RECEPTION";
    private static final String PASSWORD = "PASSWORD";
    private static final String PIN = "PIN";

    private final AuditEntryRepository entries;
    private final CurrentUser currentUser;
    private final Clock clock;

    @EventListener
    public void on(LoginSucceeded event) {
        entries.save(about(USER, event.userId()).action(AuditAction.LOGIN_SUCCEEDED).userId(event.userId())
                .newValue(event.withPin() ? PIN : PASSWORD).build());
    }

    @EventListener
    public void on(LoginFailed event) {
        entries.save(about(USER, event.userIdOrNullWhenUnknown()).action(AuditAction.LOGIN_FAILED)
                .newValue(event.withPin() ? PIN : PASSWORD).build());
    }

    @EventListener
    public void on(AccountLocked event) {
        entries.save(about(USER, event.userId()).action(AuditAction.ACCOUNT_LOCKED)
                .newValue(event.until().toString()).build());
    }

    @EventListener
    public void on(AccountChanged event) {
        entries.save(about(USER, event.userId()).action(AuditAction.valueOf(event.change().name()))
                .userId(event.changedBy()).oldValue(event.before()).newValue(event.after()).build());
    }

    @EventListener
    public void on(StockCorrected event) {
        entries.save(about(VARIANT, event.variantId()).action(AuditAction.STOCK_CORRECTED)
                .userId(event.userId()).storeId(event.storeId())
                .oldValue(String.valueOf(event.quantityBefore())).newValue(String.valueOf(event.quantityAfter()))
                .reason(event.reason()).build());
    }

    @EventListener
    public void on(StockSplitRecorded event) {
        entries.save(about(VARIANT, event.variantId()).action(AuditAction.STOCK_SPLIT)
                .userId(event.userId()).storeId(event.storeId())
                .oldValue(String.valueOf(event.quantityBefore())).newValue(String.valueOf(event.quantityAfter()))
                .build());
    }

    @EventListener
    public void on(ReceptionCreated event) {
        entries.save(about(RECEPTION, event.receptionId()).action(AuditAction.RECEPTION_CREATED)
                .userId(event.userId()).storeId(event.storeId()).newValue(event.label()).build());
    }

    @EventListener
    public void on(ReceptionInvoiceReplaced event) {
        entries.save(about(RECEPTION, event.receptionId()).action(AuditAction.RECEPTION_INVOICE_REPLACED)
                .userId(event.userId()).storeId(event.storeId())
                .oldValue(String.valueOf(event.linesBefore())).newValue(String.valueOf(event.linesAfter()))
                .build());
    }

    @EventListener
    public void on(ReceptionValidated event) {
        entries.save(about(RECEPTION, event.receptionId()).action(AuditAction.RECEPTION_VALIDATED)
                .userId(event.userId()).storeId(event.storeId()).newValue(String.valueOf(event.pieces()))
                .build());
    }

    @EventListener
    public void on(ReceptionCancelled event) {
        entries.save(about(RECEPTION, event.receptionId()).action(AuditAction.RECEPTION_CANCELLED)
                .userId(event.userId()).storeId(event.storeId()).build());
    }

    @EventListener
    public void on(ProductPriceChanged event) {
        priceChange(AuditAction.PURCHASE_PRICE_CHANGED, event.productId(),
                new BigDecimal[] {event.oldPurchasePrice(), event.newPurchasePrice()});
        priceChange(AuditAction.SALE_PRICE_CHANGED, event.productId(),
                new BigDecimal[] {event.oldSalePrice(), event.newSalePrice()});
    }

    @EventListener
    public void on(CashSessionOpened event) {
        entries.save(about(CASH_SESSION, event.sessionId()).action(AuditAction.CASH_SESSION_OPENED)
                .userId(event.userId()).storeId(event.storeId())
                .newValue(event.openingFloat().toPlainString()).build());
    }

    @EventListener
    public void on(CashMovementRecorded event) {
        entries.save(about(CASH_SESSION, event.sessionId())
                .action(event.takenOut() ? AuditAction.CASH_TAKEN_OUT : AuditAction.CASH_PUT_IN)
                .userId(event.userId()).storeId(event.storeId())
                .newValue(event.amount().toPlainString()).reason(event.reason()).build());
    }

    @EventListener
    public void on(CashSessionClosed event) {
        entries.save(about(CASH_SESSION, event.sessionId()).action(AuditAction.CASH_SESSION_CLOSED)
                .userId(event.userId()).storeId(event.storeId())
                .oldValue(event.expectedCash().toPlainString()).newValue(event.countedCash().toPlainString())
                .build());
    }

    private void priceChange(AuditAction action, UUID productId, BigDecimal[] oldAndNew) {
        if (oldAndNew[0].compareTo(oldAndNew[1]) != 0) {
            entries.save(about("PRODUCT", productId).action(action).userId(currentUser.id())
                    .oldValue(oldAndNew[0].toPlainString()).newValue(oldAndNew[1].toPlainString()).build());
        }
    }

    private AuditEntry.AuditEntryBuilder about(String subjectType, UUID subjectId) {
        return AuditEntry.builder().occurredAt(clock.instant()).subjectType(subjectType).subjectId(subjectId);
    }
}
