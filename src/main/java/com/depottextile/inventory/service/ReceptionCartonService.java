package com.depottextile.inventory.service;

import com.depottextile.identity.CallerRights;
import com.depottextile.identity.Role;
import com.depottextile.inventory.dto.CartonScanRequest;
import com.depottextile.inventory.dto.CartonsRequest;
import com.depottextile.inventory.dto.ReceptionResponse;
import com.depottextile.inventory.entity.Reception;
import com.depottextile.inventory.entity.ReceptionLine;
import com.depottextile.inventory.entity.ReceptionScan;
import com.depottextile.inventory.exception.InvalidReceptionException;
import com.depottextile.inventory.repository.ReceptionRepository;
import com.depottextile.inventory.repository.ReceptionScanRepository;
import com.depottextile.shared.ConflictException;
import com.depottextile.shared.NotFoundException;
import java.time.Clock;
import java.util.Collections;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class ReceptionCartonService {

    private final ReceptionRepository receptions;
    private final ReceptionScanRepository scans;
    private final ReceptionCatalog catalog;
    private final CallerRights rights;
    private final Clock clock;

    public ReceptionResponse scan(UUID id, CartonScanRequest request) {
        Reception reception = locked(id);
        Optional<ReceptionScan> sentBefore = scans.findById(request.requestId());
        if (sentBefore.isPresent()) {
            return catalog.view(sameReception(sentBefore.get(), reception));
        }
        reception.requireDraft();
        reception.lineHolding(request.code())
                .ifPresentOrElse(ReceptionLine::oneMoreCarton, () -> place(reception, request));
        scans.save(new ReceptionScan(request.requestId(), id, clock.instant()));
        receptions.flush();
        return catalog.view(reception);
    }

    public ReceptionResponse changeCartons(UUID id, UUID lineId, CartonsRequest request) {
        Reception reception = locked(id);
        reception.requireDraft();
        ReceptionLine line = reception.line(lineId);
        if (request.count() == 0 && !line.isInvoice()) {
            throw new InvalidReceptionException("inventory.reception.cartons-required");
        }
        line.changeCartons(request.count(), request.piecesPerCarton());
        return catalog.view(reception);
    }

    public ReceptionResponse removeLine(UUID id, UUID lineId) {
        Reception reception = locked(id);
        reception.requireDraft();
        ReceptionLine line = reception.line(lineId);
        if (line.isInvoice() && !rights.atLeast(Role.MANAGER)) {
            throw new AccessDeniedException("Only a manager removes an invoice line");
        }
        reception.remove(line);
        return catalog.view(reception);
    }

    private void place(Reception reception, CartonScanRequest request) {
        catalog.requireBrands(Set.of(request.brandId()));
        catalog.requireCategories(Collections.singleton(request.categoryId()));
        Optional<ReceptionLine> invoiced = reception.invoiceLineFor(request.brandId(), request.categoryId());
        ReceptionLine line = invoiced
                .orElseGet(() -> new ReceptionLine(reception, request.brandId(), request.categoryId()));
        if (invoiced.isEmpty()) {
            reception.add(line);
        }
        line.take(request.code(), request.categoryId(), request.piecesPerCarton());
    }

    private Reception locked(UUID id) {
        return receptions.lock(id).orElseThrow(() -> new NotFoundException("inventory.reception.not-found"));
    }

    private static Reception sameReception(ReceptionScan scan, Reception reception) {
        if (!scan.getReceptionId().equals(reception.getId())) {
            throw new ConflictException("inventory.reception.scan-request-reused");
        }
        return reception;
    }
}
