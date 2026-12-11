package com.depottextile.inventory.controller;

import com.depottextile.inventory.dto.StockCorrectionRequest;
import com.depottextile.inventory.dto.StockLevelResponse;
import com.depottextile.inventory.dto.StockMovementResponse;
import com.depottextile.inventory.dto.VariantStockResponse;
import com.depottextile.inventory.service.StockService;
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
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/stock")
@RequiredArgsConstructor
@Tag(name = "Stock", description = "Stock per variant and per store, corrections and the journal of movements")
public class StockController {

    private final StockService service;

    @GetMapping("/variants/{variantId}")
    @PreAuthorize("hasRole('CASHIER')")
    @Operation(summary = "Stock of a variant in each store; the total is the sum of the stores")
    public VariantStockResponse ofVariant(@PathVariable UUID variantId) {
        return service.ofVariant(variantId);
    }

    @GetMapping("/stores/{storeId}")
    @PreAuthorize("hasRole('CASHIER')")
    @Operation(summary = "Stock levels of a store, by page")
    public PagedModel<StockLevelResponse> ofStore(
            @PathVariable UUID storeId, @ParameterObject @PageableDefault(sort = "variantId") Pageable pageable) {
        return new PagedModel<>(service.ofStore(storeId, pageable));
    }

    @PostMapping("/corrections")
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Set the stock of a variant in a store to the counted quantity",
            description = "Records a movement of type CORRECTION with the difference, the user and the reason. "
                    + "A count equal to the current stock records nothing.")
    public StockLevelResponse correct(@Valid @RequestBody StockCorrectionRequest request) {
        return service.correct(request);
    }

    @GetMapping("/movements")
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Journal of stock movements, by page, optionally for one variant or one store")
    public PagedModel<StockMovementResponse> movements(
            @RequestParam(required = false) UUID variantId,
            @RequestParam(required = false) UUID storeId,
            @ParameterObject @PageableDefault(sort = "occurredAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return new PagedModel<>(service.movements(variantId, storeId, pageable));
    }
}
