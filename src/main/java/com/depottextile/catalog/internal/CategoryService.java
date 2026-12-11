package com.depottextile.catalog.internal;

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
class CategoryService {

    private final CategoryRepository categories;
    private final ProductRepository products;
    private final CatalogMapper mapper;

    Page<CategoryResponse> list(Pageable pageable) {
        return categories.findAll(pageable).map(mapper::toResponse);
    }

    @Transactional
    CategoryResponse create(NamedRequest request) {
        rejectNameAlreadyUsed(request.name());
        return mapper.toResponse(categories.save(new Category(request.name())));
    }

    @Transactional
    CategoryResponse rename(UUID id, NamedRequest request) {
        Category category = find(id);
        if (!category.getName().equalsIgnoreCase(request.name())) {
            rejectNameAlreadyUsed(request.name());
        }
        category.rename(request.name());
        return mapper.toResponse(category);
    }

    @Transactional
    void delete(UUID id) {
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
