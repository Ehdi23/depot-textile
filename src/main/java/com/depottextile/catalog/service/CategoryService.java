package com.depottextile.catalog.service;

import com.depottextile.catalog.dto.CategoryResponse;
import com.depottextile.catalog.dto.NamedRequest;
import com.depottextile.catalog.entity.Category;
import com.depottextile.catalog.mapper.CatalogMapper;
import com.depottextile.catalog.repository.CategoryRepository;
import com.depottextile.catalog.repository.ProductRepository;
import com.depottextile.shared.ConflictException;
import com.depottextile.shared.NotFoundException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CategoryService {

    private final CategoryRepository categories;
    private final ProductRepository products;
    private final CatalogMapper mapper;

    public Page<CategoryResponse> list(Pageable pageable) {
        return categories.findAll(pageable).map(mapper::toResponse);
    }

    @Transactional
    public CategoryResponse create(NamedRequest request) {
        rejectNameAlreadyUsed(request.name());
        return mapper.toResponse(categories.save(new Category(request.name())));
    }

    @Transactional
    public CategoryResponse rename(UUID id, NamedRequest request) {
        Category category = find(id);
        if (!category.getName().equalsIgnoreCase(request.name())) {
            rejectNameAlreadyUsed(request.name());
        }
        category.rename(request.name());
        return mapper.toResponse(category);
    }

    @Transactional
    public void delete(UUID id) {
        Category category = find(id);
        if (products.existsByCategory(category)) {
            throw new ConflictException("catalog.category.in-use");
        }
        categories.delete(category);
    }

    private Category find(UUID id) {
        return categories.findById(id).orElseThrow(() -> new NotFoundException("catalog.category.not-found"));
    }

    private void rejectNameAlreadyUsed(String name) {
        if (categories.existsByNameIgnoreCase(name)) {
            throw new ConflictException("catalog.category.name-taken", name);
        }
    }
}
