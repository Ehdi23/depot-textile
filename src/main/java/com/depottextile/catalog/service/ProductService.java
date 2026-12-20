package com.depottextile.catalog.service;

import com.depottextile.catalog.NewProduct;
import com.depottextile.catalog.ProductPriceChanged;
import com.depottextile.catalog.ProductVariants;
import com.depottextile.catalog.SellableVariant;
import com.depottextile.catalog.dto.ProductRequest;
import com.depottextile.catalog.dto.ProductResponse;
import com.depottextile.catalog.dto.ProductSearchRequest;
import com.depottextile.catalog.dto.ProductSummaryResponse;
import com.depottextile.catalog.dto.ProductUpdateRequest;
import com.depottextile.catalog.dto.ShelfLabelResponse;
import com.depottextile.catalog.dto.VariantRequest;
import com.depottextile.catalog.dto.VariantResponse;
import com.depottextile.catalog.dto.VariantUpdateRequest;
import com.depottextile.catalog.entity.Brand;
import com.depottextile.catalog.entity.Category;
import com.depottextile.catalog.entity.Product;
import com.depottextile.catalog.entity.ProductVariant;
import com.depottextile.catalog.mapper.CatalogMapper;
import com.depottextile.catalog.repository.BrandRepository;
import com.depottextile.catalog.repository.CategoryRepository;
import com.depottextile.catalog.repository.ProductRepository;
import com.depottextile.catalog.repository.ProductVariantRepository;
import com.depottextile.catalog.repository.VariantCount;
import com.depottextile.shared.ConflictException;
import com.depottextile.shared.InvalidReferenceException;
import com.depottextile.shared.NotFoundException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProductService implements ProductVariants {

    private static final String PRODUCT_NOT_FOUND = "catalog.product.not-found";
    private static final String VARIANT_NOT_FOUND = "catalog.variant.not-found";
    private static final String VARIANT_DUPLICATE = "catalog.variant.duplicate";

    private final ProductRepository products;
    private final ProductVariantRepository variants;
    private final CategoryRepository categories;
    private final BrandRepository brands;
    private final CatalogMapper mapper;
    private final ApplicationEventPublisher events;

    public Page<ProductSummaryResponse> list(ProductSearchRequest search, Pageable pageable) {
        Page<Product> page = products.findAll(ProductSearch.matching(search), pageable);
        Map<UUID, Long> variantCounts = variants.countByProduct(page.map(Product::getId).getContent()).stream()
                .collect(Collectors.toMap(VariantCount::getProductId, VariantCount::getVariants));
        return page.map(product ->
                mapper.toSummary(product, variantCounts.getOrDefault(product.getId(), 0L).intValue()));
    }

    public Optional<ProductResponse> createdBy(UUID requestId) {
        return products.findWithVariantsByRequestId(requestId).map(mapper::toResponse);
    }

    public ProductResponse get(UUID id) {
        return mapper.toResponse(find(id));
    }

    @Transactional
    public ProductResponse create(ProductRequest request) {
        Optional<ProductResponse> sentBefore = createdBy(request.requestId());
        if (sentBefore.isPresent()) {
            return sentBefore.get();
        }
        Product product = new Product(
                referenceFor(request.reference()), request.name(), request.purchasePrice(), request.salePrice())
                .createdBy(request.requestId());
        product.setDescription(request.description());
        product.setCategory(category(request.categoryId()));
        product.setBrand(brand(request.brandId()));
        product.setAlertThreshold(request.alertThreshold());
        request.variants().forEach(variant -> attachVariant(product, variant));
        return mapper.toResponse(products.saveAndFlush(product));
    }

    @Transactional
    public ProductResponse update(UUID id, ProductUpdateRequest request) {
        Product product = find(id);
        BigDecimal oldPurchasePrice = product.getPurchasePrice();
        BigDecimal oldSalePrice = product.getSalePrice();
        apply(request, product);
        if (oldPurchasePrice.compareTo(request.purchasePrice()) != 0
                || oldSalePrice.compareTo(request.salePrice()) != 0) {
            events.publishEvent(new ProductPriceChanged(
                    id, oldPurchasePrice, request.purchasePrice(), oldSalePrice, request.salePrice()));
        }
        return mapper.toResponse(products.saveAndFlush(product));
    }

    @Transactional
    public VariantResponse addVariant(UUID productId, VariantRequest request) {
        Product product = products.lock(productId)
                .orElseThrow(() -> new NotFoundException(PRODUCT_NOT_FOUND));
        ProductVariant variant = attachVariant(product, request);
        products.flush();
        return mapper.toResponse(variant);
    }

    @Transactional
    public VariantResponse updateVariant(UUID productId, UUID variantId, VariantUpdateRequest request) {
        Product product = products.lock(productId)
                .orElseThrow(() -> new NotFoundException(VARIANT_NOT_FOUND));
        ProductVariant variant = variants.findByIdAndProductId(variantId, productId)
                .orElseThrow(() -> new NotFoundException(VARIANT_NOT_FOUND));
        if (product.hasVariantOtherThan(variant, request.size(), request.colour())) {
            throw new ConflictException(VARIANT_DUPLICATE);
        }
        if (request.barcode() != null && !request.barcode().equals(variant.getBarcode())) {
            rejectBarcodeAlreadyUsed(request.barcode());
        }
        variant.relabel(request.size(), request.colour());
        variant.setBarcode(request.barcode());
        variant.setActive(request.active());
        return mapper.toResponse(variant);
    }

    @Override
    @Transactional
    public SellableVariant variantWith(UUID productId, String size, String colour) {
        Product product = products.lock(productId)
                .orElseThrow(() -> new NotFoundException(PRODUCT_NOT_FOUND));
        VariantRequest wanted = new VariantRequest(null, size, colour, null);
        ProductVariant variant = product.variantWith(wanted.size(), wanted.colour())
                .orElseGet(() -> attachVariant(product, wanted));
        products.flush();
        return mapper.toSellable(variant);
    }

    @Override
    @Transactional
    public UUID newProduct(NewProduct article) {
        Product product = new Product(
                referenceFor(null), article.name(), article.purchasePrice(), article.salePrice());
        product.setBrand(brand(article.brandId()));
        product.setCategory(category(article.categoryId()));
        return products.saveAndFlush(product).getId();
    }

    private void apply(ProductUpdateRequest request, Product product) {
        product.setName(request.name());
        product.setDescription(request.description());
        product.setCategory(category(request.categoryId()));
        product.setBrand(brand(request.brandId()));
        product.setPurchasePrice(request.purchasePrice());
        product.setSalePrice(request.salePrice());
        product.setAlertThreshold(request.alertThreshold());
        product.setActive(request.active());
    }

    private ProductVariant attachVariant(Product product, VariantRequest request) {
        if (product.hasVariant(request.size(), request.colour())) {
            throw new ConflictException(VARIANT_DUPLICATE);
        }
        if (request.barcode() != null) {
            rejectBarcodeAlreadyUsed(request.barcode());
        }
        ProductVariant variant = product.addVariant(skuFor(product, request.sku()), request.size(), request.colour());
        variant.setBarcode(request.barcode());
        return variant;
    }

    private String referenceFor(String requested) {
        if (requested == null) {
            String generated;
            do {
                generated = String.format("P-%06d", products.nextReferenceNumber());
            } while (products.existsByReference(generated));
            return generated;
        }
        if (products.existsByReference(requested)) {
            throw new ConflictException("catalog.product.reference-taken", requested);
        }
        return requested;
    }

    private String skuFor(Product product, String requested) {
        if (requested == null) {
            int number = product.getVariants().size();
            String generated;
            do {
                number++;
                generated = String.format("%s-%02d", product.getReference(), number);
            } while (variants.existsBySku(generated));
            return generated;
        }
        if (variants.existsBySku(requested)) {
            throw new ConflictException("catalog.variant.sku-taken", requested);
        }
        return requested;
    }

    private void rejectBarcodeAlreadyUsed(String barcode) {
        if (variants.existsByBarcode(barcode)) {
            throw new ConflictException("catalog.variant.barcode-taken", barcode);
        }
    }

    public List<ShelfLabelResponse> labels(UUID productId) {
        return find(productId).getVariants().stream()
                .filter(ProductVariant::isActive)
                .map(mapper::toLabel)
                .toList();
    }

    private Product find(UUID id) {
        return products.findWithVariantsById(id)
                .orElseThrow(() -> new NotFoundException(PRODUCT_NOT_FOUND));
    }

    private Category category(UUID id) {
        if (id == null) {
            return null;
        }
        return categories.findById(id).orElseThrow(() -> new InvalidReferenceException("catalog.category.unknown"));
    }

    private Brand brand(UUID id) {
        if (id == null) {
            return null;
        }
        return brands.findById(id).orElseThrow(() -> new InvalidReferenceException("catalog.brand.unknown"));
    }
}
