package com.depottextile.catalog.controller;

import com.depottextile.catalog.dto.ProductRequest;
import com.depottextile.catalog.dto.ProductResponse;
import com.depottextile.catalog.dto.ProductSearchRequest;
import com.depottextile.catalog.dto.ProductSummaryResponse;
import com.depottextile.catalog.dto.ProductUpdateRequest;
import com.depottextile.catalog.dto.ShelfLabelResponse;
import com.depottextile.catalog.dto.VariantRequest;
import com.depottextile.catalog.dto.VariantResponse;
import com.depottextile.catalog.dto.VariantUpdateRequest;
import com.depottextile.catalog.service.ProductCreation;
import com.depottextile.catalog.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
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
@RequestMapping("/api/products")
@RequiredArgsConstructor
@PreAuthorize("hasRole('MANAGER')")
@Tag(name = "Product", description = "Products and their variants, with purchase prices: managers only")
public class ProductController {

    private final ProductService service;
    private final ProductCreation creation;

    @GetMapping
    @Operation(summary = "List the products, by page, without their variants",
            description = "Optionally filtered by a text (name, reference, exact barcode or SKU), a category, "
                    + "a brand and the activity; a product must pass every filter given. "
                    + "Each line carries the number of its variants, active or not.")
    public PagedModel<ProductSummaryResponse> list(
            @ParameterObject ProductSearchRequest search,
            @ParameterObject @PageableDefault(sort = "reference") Pageable pageable) {
        return new PagedModel<>(service.list(search, pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Read a product with its variants")
    public ProductResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a product",
            description = "The reference and the SKU of each variant are generated when absent. "
                    + "Without variants, the product gets a single variant without size or colour. "
                    + "requestId is a UUID chosen by the caller: sending the same creation again answers "
                    + "with the product created the first time and creates nothing more.")
    public ProductResponse create(@Valid @RequestBody ProductRequest request) {
        return creation.create(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a product; a product is deactivated, never deleted")
    public ProductResponse update(@PathVariable UUID id, @Valid @RequestBody ProductUpdateRequest request) {
        return service.update(id, request);
    }

    @GetMapping("/{id}/labels")
    @Operation(summary = "Data of the QR shelf labels of a product, one per active variant",
            description = "The QR code carries only the identifier of the variant. "
                    + "The register reads price and stock from the database at each scan.")
    public List<ShelfLabelResponse> labels(@PathVariable UUID id) {
        return service.labels(id);
    }

    @PostMapping("/{id}/variants")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a variant to a product; its size and colour combination must be new")
    public VariantResponse addVariant(@PathVariable UUID id, @Valid @RequestBody VariantRequest request) {
        return service.addVariant(id, request);
    }

    @PutMapping("/{id}/variants/{variantId}")
    @Operation(summary = "Replace the size, the colour, the barcode and the activity of a variant",
            description = "Every field is replaced: an absent or blank size, colour or barcode is cleared. "
                    + "The SKU never changes, and stock and past sales stay attached to the variant. "
                    + "Refused when another variant of the product already has this size and colour.")
    public VariantResponse updateVariant(
            @PathVariable UUID id, @PathVariable UUID variantId, @Valid @RequestBody VariantUpdateRequest request) {
        return service.updateVariant(id, variantId, request);
    }
}
