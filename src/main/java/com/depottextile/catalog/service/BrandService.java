package com.depottextile.catalog.service;

import com.depottextile.catalog.dto.BrandResponse;
import com.depottextile.catalog.dto.NamedRequest;
import com.depottextile.catalog.entity.Brand;
import com.depottextile.catalog.mapper.CatalogMapper;
import com.depottextile.catalog.repository.BrandRepository;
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
public class BrandService {

    private final BrandRepository brands;
    private final ProductRepository products;
    private final CatalogMapper mapper;

    public Page<BrandResponse> list(Pageable pageable) {
        return brands.findAll(pageable).map(mapper::toResponse);
    }

    @Transactional
    public BrandResponse create(NamedRequest request) {
        rejectNameAlreadyUsed(request.name());
        return mapper.toResponse(brands.save(new Brand(request.name())));
    }

    @Transactional
    public BrandResponse rename(UUID id, NamedRequest request) {
        Brand brand = find(id);
        if (!brand.getName().equalsIgnoreCase(request.name())) {
            rejectNameAlreadyUsed(request.name());
        }
        brand.rename(request.name());
        return mapper.toResponse(brand);
    }

    @Transactional
    public void delete(UUID id) {
        Brand brand = find(id);
        if (products.existsByBrand(brand)) {
            throw new ConflictException("catalog.brand.in-use");
        }
        brands.delete(brand);
    }

    private Brand find(UUID id) {
        return brands.findById(id).orElseThrow(() -> new NotFoundException("catalog.brand.not-found"));
    }

    private void rejectNameAlreadyUsed(String name) {
        if (brands.existsByNameIgnoreCase(name)) {
            throw new ConflictException("catalog.brand.name-taken", name);
        }
    }
}
