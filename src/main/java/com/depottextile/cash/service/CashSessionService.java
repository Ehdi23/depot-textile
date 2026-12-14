package com.depottextile.cash.service;

import com.depottextile.cash.CashDesk;
import com.depottextile.cash.CashMovementRecorded;
import com.depottextile.cash.CashSessionClosed;
import com.depottextile.cash.CashSessionOpened;
import com.depottextile.cash.ClosingCheck;
import com.depottextile.cash.dto.CashMovementRequest;
import com.depottextile.cash.dto.CashMovementResponse;
import com.depottextile.cash.dto.CashSessionResponse;
import com.depottextile.cash.dto.CloseSessionRequest;
import com.depottextile.cash.dto.OpenSessionRequest;
import com.depottextile.cash.entity.CashMovement;
import com.depottextile.cash.entity.CashMovementType;
import com.depottextile.cash.entity.CashSession;
import com.depottextile.cash.mapper.CashMapper;
import com.depottextile.cash.repository.CashMovementRepository;
import com.depottextile.cash.repository.CashSessionRepository;
import com.depottextile.identity.CurrentUser;
import com.depottextile.shared.ConflictException;
import com.depottextile.shared.InvalidReferenceException;
import com.depottextile.shared.NotFoundException;
import com.depottextile.store.RegisterInfo;
import com.depottextile.store.StoreDirectory;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CashSessionService implements CashDesk {

    private static final String ALREADY_OPEN = "cash.session.already-open";
    private static final String NONE_OPEN = "cash.session.none-open";
    private static final String NOT_FOUND = "cash.session.not-found";

    private final CashSessionRepository sessions;
    private final CashMovementRepository movements;
    private final CashMapper mapper;
    private final StoreDirectory stores;
    private final CurrentUser currentUser;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final List<ClosingCheck> closingChecks;

    @Transactional
    public CashSessionResponse open(OpenSessionRequest request) {
        RegisterInfo register = stores.findRegister(request.registerId())
                .orElseThrow(() -> new InvalidReferenceException("cash.register.unknown"));
        if (!register.active() || !register.store().active()) {
            throw new ConflictException("cash.register.inactive");
        }
        if (sessions.existsByOpenRegisterId(register.id())) {
            throw new ConflictException(ALREADY_OPEN);
        }
        CashSession session = new CashSession(register.id(), register.store().id(), request.openingFloat(),
                currentUser.id(), clock.instant());
        return mapper.toResponse(saved(session));
    }

    private CashSession saved(CashSession session) {
        try {
            CashSession saved = sessions.saveAndFlush(session);
            events.publishEvent(new CashSessionOpened(saved.getId(), saved.getStoreId(), saved.getOpeningFloat(),
                    saved.getOpenedBy()));
            return saved;
        } catch (DataIntegrityViolationException | PessimisticLockingFailureException anotherCallWon) {
            throw new ConflictException(ALREADY_OPEN);
        }
    }

    public CashSessionResponse get(UUID id) {
        return mapper.toResponse(sessions.findById(id).orElseThrow(() -> new NotFoundException(NOT_FOUND)));
    }

    public CashSessionResponse openOf(UUID registerId) {
        return mapper.toResponse(sessions.findByOpenRegisterId(registerId)
                .orElseThrow(() -> new NotFoundException(NONE_OPEN)));
    }

    public Page<CashSessionResponse> list(UUID registerId, Pageable pageable) {
        Page<CashSession> page = registerId == null
                ? sessions.findAll(pageable)
                : sessions.findByRegisterId(registerId, pageable);
        return page.map(mapper::toResponse);
    }

    @Transactional
    public CashMovementResponse addMovement(UUID id, CashMovementRequest request) {
        CashSession session = locked(id);
        Optional<CashMovement> alreadyRecorded = movements.findByRequestId(request.requestId());
        if (alreadyRecorded.isPresent()) {
            return mapper.toResponse(sameSession(alreadyRecorded.get(), id));
        }
        session.recordMovement(request.type(), request.amount());
        CashMovement movement = movements.save(new CashMovement(session.getId(), request.requestId(),
                request.type(), request.amount(), request.reason(), currentUser.id(), clock.instant()));
        events.publishEvent(new CashMovementRecorded(session.getId(), session.getStoreId(),
                movement.getType() == CashMovementType.CASH_OUT, movement.getAmount(), movement.getReason(),
                movement.getUserId()));
        return mapper.toResponse(movement);
    }

    public Page<CashMovementResponse> movements(UUID id, Pageable pageable) {
        if (!sessions.existsById(id)) {
            throw new NotFoundException(NOT_FOUND);
        }
        return movements.findBySessionId(id, pageable).map(mapper::toResponse);
    }

    @Transactional
    public CashSessionResponse close(UUID id, CloseSessionRequest request) {
        CashSession session = locked(id);
        session.requireOpen();
        closingChecks.forEach(check -> check.beforeClosing(session.getRegisterId()));
        session.close(request.countedCash(), currentUser.id(), clock.instant());
        events.publishEvent(new CashSessionClosed(session.getId(), session.getStoreId(), session.getExpectedCash(),
                session.getCountedCash(), session.getClosedBy()));
        return mapper.toResponse(sessions.saveAndFlush(session));
    }

    @Override
    public void requireOpenSession(UUID registerId) {
        if (!sessions.existsByOpenRegisterId(registerId)) {
            throw new ConflictException(NONE_OPEN);
        }
    }

    @Override
    @Transactional
    public UUID recordSale(UUID registerId, BigDecimal cashKeptInDrawer, BigDecimal cardAmount) {
        CashSession session = lockedOpenOf(registerId);
        session.recordSale(cashKeptInDrawer, cardAmount);
        return session.getId();
    }

    @Override
    @Transactional
    public void lockOpenSession(UUID registerId) {
        lockedOpenOf(registerId);
    }

    private CashSession lockedOpenOf(UUID registerId) {
        return sessions.lockOpenOf(registerId).orElseThrow(() -> new ConflictException(NONE_OPEN));
    }

    private static CashMovement sameSession(CashMovement movement, UUID sessionId) {
        if (!movement.getSessionId().equals(sessionId)) {
            throw new ConflictException("cash.movement.request-reused");
        }
        return movement;
    }

    private CashSession locked(UUID id) {
        return sessions.lock(id).orElseThrow(() -> new NotFoundException(NOT_FOUND));
    }
}
