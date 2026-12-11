package com.depottextile.catalog.controller;

import com.depottextile.catalog.dto.CategoryResponse;
import com.depottextile.catalog.dto.NamedRequest;
import com.depottextile.catalog.service.CategoryService;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/categories")
@RequiredArgsConstructor
@Tag(name = "Category", description = "Categories of the catalog")
public class CategoryController {

    private final CategoryService service;

    @GetMapping
    @PreAuthorize("hasRole('CASHIER')")
    @Operation(summary = "List the categories, by page")
    public PagedModel<CategoryResponse> list(@ParameterObject @PageableDefault(sort = "name") Pageable pageable) {
        return new PagedModel<>(service.list(pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Create a category; its name must be unique")
    public CategoryResponse create(@Valid @RequestBody NamedRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Rename a category")
    public CategoryResponse rename(@PathVariable UUID id, @Valid @RequestBody NamedRequest request) {
        return service.rename(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Delete a category that no product uses")
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }
}
