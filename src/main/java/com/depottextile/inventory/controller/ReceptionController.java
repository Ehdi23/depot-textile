package com.depottextile.inventory.controller;

import com.depottextile.inventory.dto.CartonScanRequest;
import com.depottextile.inventory.dto.CartonsRequest;
import com.depottextile.inventory.dto.InvoiceRequest;
import com.depottextile.inventory.dto.ReceptionRequest;
import com.depottextile.inventory.dto.ReceptionResponse;
import com.depottextile.inventory.dto.ReceptionSummaryResponse;
import com.depottextile.inventory.dto.SortingRequest;
import com.depottextile.inventory.entity.ReceptionStatus;
import com.depottextile.inventory.service.ReceptionCartonService;
import com.depottextile.inventory.service.ReceptionService;
import com.depottextile.inventory.service.ReceptionSortingService;
import com.depottextile.inventory.service.ReceptionValidationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/receptions")
@RequiredArgsConstructor
@Tag(name = "Reception", description = "Receptions of goods: a draft with its invoice, its scanned cartons and "
        + "its sorting, which a manager validates. Nothing reaches the stock or the catalog before the validation. "
        + "Purchase prices are only shown to a manager")
public class ReceptionController {

    private final ReceptionService service;
    private final ReceptionCartonService cartons;
    private final ReceptionSortingService sorting;
    private final ReceptionValidationService validation;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CASHIER')")
    @Operation(summary = "Open the draft of a reception in a store",
            description = "requestId is a UUID chosen by the caller: sending the same creation again answers "
                    + "with the first reception and creates nothing more.")
    public ReceptionResponse create(@Valid @RequestBody ReceptionRequest request) {
        return service.create(request);
    }

    @GetMapping
    @PreAuthorize("hasRole('CASHIER')")
    @Operation(summary = "List the receptions, newest first, by page, optionally for one store or one status",
            description = "The order is fixed: a sort parameter is ignored.")
    public PagedModel<ReceptionSummaryResponse> list(
            @RequestParam(required = false) UUID storeId,
            @RequestParam(required = false) ReceptionStatus status,
            @ParameterObject Pageable pageable) {
        return new PagedModel<>(service.list(storeId, status, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('CASHIER')")
    @Operation(summary = "Read a reception with its lines, their cartons, quantities and sorting")
    public ReceptionResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PutMapping("/{id}/invoice")
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Replace the invoice lines of a draft",
            description = "Lines opened by a scan are kept. Refused while an invoice line has cartons or a "
                    + "sorting: remove them first. An empty list removes the invoice.")
    public ReceptionResponse replaceInvoice(@PathVariable UUID id, @Valid @RequestBody InvoiceRequest request) {
        return service.replaceInvoice(id, request);
    }

    @PostMapping("/{id}/scans")
    @PreAuthorize("hasRole('CASHIER')")
    @Operation(summary = "Count one scanned carton on a draft",
            description = "A code already scanned on this reception adds a carton to its line, whatever the "
                    + "rest of the request. Else the carton goes to the first invoice line of the brand whose "
                    + "category is empty, equal to the one sent, or any when none is sent; that line takes the "
                    + "category when it had none and the pieces per carton when it had no carton. Else a new "
                    + "line is opened. requestId is a UUID chosen by the caller: the same scan sent again "
                    + "answers with the reception as it is and counts nothing more.")
    public ReceptionResponse scan(@PathVariable UUID id, @Valid @RequestBody CartonScanRequest request) {
        return cartons.scan(id, request);
    }

    @PutMapping("/{id}/lines/{lineId}/cartons")
    @PreAuthorize("hasRole('CASHIER')")
    @Operation(summary = "Set the number of cartons of a line and the pieces per carton",
            description = "A line opened by a scan keeps at least one carton. Zero carton on an invoice line "
                    + "forgets its scanned codes.")
    public ReceptionResponse changeCartons(
            @PathVariable UUID id, @PathVariable UUID lineId, @Valid @RequestBody CartonsRequest request) {
        return cartons.changeCartons(id, lineId, request);
    }

    @DeleteMapping("/{id}/lines/{lineId}")
    @PreAuthorize("hasRole('CASHIER')")
    @Operation(summary = "Remove a line of a draft with its cartons and its sorting",
            description = "A cashier removes a line opened by a scan; an invoice line needs a manager.")
    public ReceptionResponse removeLine(@PathVariable UUID id, @PathVariable UUID lineId) {
        return cartons.removeLine(id, lineId);
    }

    @PutMapping("/{id}/lines/{lineId}/sorting")
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Replace the sorting of a line: its category, the quantity counted and its parts",
            description = "A part names an existing active product (productId; its name and prices are then "
                    + "ignored) or a new article (productName and salePrice; purchasePrice defaults to the one "
                    + "of the line). The same article with the same size and colour twice is refused, and the "
                    + "parts cannot exceed the real quantity of the line. Nothing is created before the "
                    + "validation.")
    public ReceptionResponse sort(
            @PathVariable UUID id, @PathVariable UUID lineId, @Valid @RequestBody SortingRequest request) {
        return sorting.sort(id, lineId, request);
    }

    @PostMapping("/{id}/validation")
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Validate a draft: create its new articles and add every part to the stock of the store",
            description = "Refused unless the reception is a draft with at least one line and every line is "
                    + "sorted. In one transaction: parts of one brand with the same new name become one product "
                    + "with a variant per size and colour, missing variants of existing products are created, "
                    + "and each part records a stock movement of type RECEPTION pointing to the reception. A "
                    + "new article sorted with two sale prices is refused. A second validation is refused and "
                    + "changes nothing; the lines and their gaps stay readable.")
    public ReceptionResponse validate(@PathVariable UUID id) {
        return validation.validate(id);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Cancel a draft; the reception stays readable and nothing reached the stock")
    public ReceptionResponse cancel(@PathVariable UUID id) {
        return service.cancel(id);
    }
}
