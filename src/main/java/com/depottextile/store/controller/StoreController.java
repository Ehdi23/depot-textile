package com.depottextile.store.controller;

import com.depottextile.store.dto.RegisterRequest;
import com.depottextile.store.dto.RegisterResponse;
import com.depottextile.store.dto.StoreRequest;
import com.depottextile.store.dto.StoreResponse;
import com.depottextile.store.service.StoreService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/stores")
@RequiredArgsConstructor
@Tag(name = "Store", description = "Stores, their settings, receipt template and cash registers")
public class StoreController {

    private final StoreService service;

    @GetMapping
    @PreAuthorize("hasRole('CASHIER')")
    @Operation(summary = "List the stores, by page")
    public PagedModel<StoreResponse> list(@ParameterObject @PageableDefault(sort = "code") Pageable pageable) {
        return new PagedModel<>(service.list(pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('CASHIER')")
    @Operation(summary = "Read a store with its settings and receipt template")
    public StoreResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a store")
    public StoreResponse create(@Valid @RequestBody StoreRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update a store, its settings and its receipt template")
    public StoreResponse update(@PathVariable UUID id, @Valid @RequestBody StoreRequest request) {
        return service.update(id, request);
    }

    @GetMapping("/{id}/registers")
    @PreAuthorize("hasRole('CASHIER')")
    @Operation(summary = "List the cash registers of a store, by page")
    public PagedModel<RegisterResponse> listRegisters(
            @PathVariable UUID id, @ParameterObject @PageableDefault(sort = "code") Pageable pageable) {
        return new PagedModel<>(service.listRegisters(id, pageable));
    }

    @PostMapping("/{id}/registers")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Add a cash register to a store; its code is unique inside the store")
    public RegisterResponse createRegister(@PathVariable UUID id, @Valid @RequestBody RegisterRequest request) {
        return service.createRegister(id, request);
    }

    @PutMapping("/{id}/registers/{registerId}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Rename, recode or deactivate a cash register")
    public RegisterResponse updateRegister(
            @PathVariable UUID id, @PathVariable UUID registerId, @Valid @RequestBody RegisterRequest request) {
        return service.updateRegister(id, registerId, request);
    }
}
