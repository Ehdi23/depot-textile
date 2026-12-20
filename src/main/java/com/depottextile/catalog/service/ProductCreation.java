package com.depottextile.catalog.service;

import com.depottextile.catalog.dto.ProductRequest;
import com.depottextile.catalog.dto.ProductResponse;
import com.depottextile.shared.ConflictException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ProductCreation {

    private final ProductService products;

    public ProductResponse create(ProductRequest request) {
        try {
            return products.create(request);
        } catch (ConflictException | DataIntegrityViolationException transactionLostToTheSameRequest) {
            return products.createdBy(request.requestId()).orElseThrow(() -> transactionLostToTheSameRequest);
        }
    }
}
