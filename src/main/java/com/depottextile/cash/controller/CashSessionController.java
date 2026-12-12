package com.depottextile.cash.controller;

import com.depottextile.cash.dto.CashMovementRequest;
import com.depottextile.cash.dto.CashMovementResponse;
import com.depottextile.cash.dto.CashSessionResponse;
import com.depottextile.cash.dto.CloseSessionRequest;
import com.depottextile.cash.dto.OpenSessionRequest;
import com.depottextile.cash.service.CashSessionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cash-sessions")
@RequiredArgsConstructor
@Tag(name = "Cash session", description = "Register sessions: opening float, cash in and out, closing report")
public class CashSessionController {

    private final CashSessionService service;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CASHIER')")
    @Operation(summary = "Open the session of a register with its opening float",
            description = "A register has one open session at most. No sale is possible on a register "
                    + "without an open session.")
    public CashSessionResponse open(@Valid @RequestBody OpenSessionRequest request) {
        return service.open(request);
    }

    @GetMapping
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "History of the sessions, by page, optionally for one register")
    public PagedModel<CashSessionResponse> list(
            @RequestParam(required = false) UUID registerId,
            @ParameterObject @PageableDefault(sort = "openedAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return new PagedModel<>(service.list(registerId, pageable));
    }

    @GetMapping("/open")
    @PreAuthorize("hasRole('CASHIER')")
    @Operation(summary = "The open session of a register, if it has one")
    public CashSessionResponse openOf(@RequestParam UUID registerId) {
        return service.openOf(registerId);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('CASHIER')")
    @Operation(summary = "Read a session with its totals",
            description = "Expected cash = opening float + cash sales + cash in - cash out.")
    public CashSessionResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping("/{id}/movements")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CASHIER')")
    @Operation(summary = "Put cash in the drawer or take cash out of it, with a reason",
            description = "Taking out more than the drawer holds is refused. requestId is a UUID chosen by "
                    + "the caller: sending the same movement again answers with the first one and records "
                    + "nothing more.")
    public CashMovementResponse addMovement(@PathVariable UUID id, @Valid @RequestBody CashMovementRequest request) {
        return service.addMovement(id, request);
    }

    @GetMapping("/{id}/movements")
    @PreAuthorize("hasRole('CASHIER')")
    @Operation(summary = "Cash put in and taken out during a session, by page")
    public PagedModel<CashMovementResponse> movements(
            @PathVariable UUID id, @ParameterObject @PageableDefault(sort = "occurredAt") Pageable pageable) {
        return new PagedModel<>(service.movements(id, pageable));
    }

    @PostMapping("/{id}/closing")
    @PreAuthorize("hasRole('CASHIER')")
    @Operation(summary = "Close the session with the cash counted in the drawer",
            description = "The difference between the counted and the expected cash is kept. A closed "
                    + "session can no longer change.")
    public CashSessionResponse close(@PathVariable UUID id, @Valid @RequestBody CloseSessionRequest request) {
        return service.close(id, request);
    }
}
