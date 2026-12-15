package com.depottextile.inventory.controller;

import com.depottextile.inventory.dto.ProductStockResponse;
import com.depottextile.inventory.dto.StockCorrectionRequest;
import com.depottextile.inventory.dto.StockLevelResponse;
import com.depottextile.inventory.dto.StockMovementResponse;
import com.depottextile.inventory.dto.StockSplitRequest;
import com.depottextile.inventory.dto.StockSplitResponse;
import com.depottextile.inventory.dto.VariantStockResponse;
import com.depottextile.inventory.service.StockService;
import com.depottextile.inventory.service.StockSplitService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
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
@RequestMapping("/api/stock")
@RequiredArgsConstructor
@Tag(name = "Stock", description = "Stock per variant and per store, corrections and the journal of movements")
public class StockController {

    private final StockService service;
    private final StockSplitService splits;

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

    @GetMapping("/stores/{storeId}/products")
    @PreAuthorize("hasRole('CASHIER')")
    @Operation(summary = "Stock of products in a store: total and lowest level of their active variants",
            description = "One entry per requested product that exists, in the order asked; an unknown "
                    + "identifier is left out. A variant never counted in the store has 0, and a product "
                    + "without active variant has a total and a lowest level of 0. At most 200 products.")
    public List<ProductStockResponse> ofProducts(
            @PathVariable UUID storeId,
            @Parameter(description = "Identifiers of the products, separated by commas: 1 to 200")
            @RequestParam List<UUID> productIds) {
        return service.ofProducts(storeId, productIds);
    }

    @PostMapping("/corrections")
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Set the stock of a variant in a store to the counted quantity",
            description = "Records a movement of type CORRECTION with the difference, the user and the reason. "
                    + "A count equal to the current stock records nothing.")
    public StockLevelResponse correct(@Valid @RequestBody StockCorrectionRequest request) {
        return service.correct(request);
    }

    @PostMapping("/splits")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Spread the stock of a variant in a store over sizes and colours of the same product",
            description = "Each part goes to the variant of the product with that size and colour, created "
                    + "when it does not exist; the split variant loses the sum and is never deactivated. "
                    + "Refused when the sum exceeds its stock in the store. Every change records a movement "
                    + "of type SPLIT pointing to the split. requestId is a UUID chosen by the caller: sending "
                    + "the same split again answers with the first one and records nothing more.")
    public StockSplitResponse split(@Valid @RequestBody StockSplitRequest request) {
        return splits.split(request);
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
