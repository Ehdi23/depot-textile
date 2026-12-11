package com.depottextile.catalog.controller;

import com.depottextile.catalog.SellableVariant;
import com.depottextile.catalog.service.VariantLookupService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/variants")
@RequiredArgsConstructor
@PreAuthorize("hasRole('CASHIER')")
@Tag(name = "Variant lookup", description = "What the register reads after a scan: the article and its sale price")
public class VariantController {

    private final VariantLookupService service;

    @GetMapping("/{id}")
    @Operation(summary = "Find a variant by its identifier, the one a QR shelf label carries")
    public SellableVariant byId(@PathVariable UUID id) {
        return service.byId(id);
    }

    @GetMapping("/by-barcode/{barcode}")
    @Operation(summary = "Find a variant by its barcode")
    public SellableVariant byBarcode(@PathVariable String barcode) {
        return service.byBarcode(barcode);
    }

    @GetMapping("/by-sku/{sku}")
    @Operation(summary = "Find a variant by its SKU")
    public SellableVariant bySku(@PathVariable String sku) {
        return service.bySku(sku);
    }
}
