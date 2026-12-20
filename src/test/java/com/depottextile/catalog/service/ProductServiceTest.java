package com.depottextile.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.depottextile.catalog.dto.ProductRequest;
import com.depottextile.catalog.dto.ProductResponse;
import com.depottextile.catalog.dto.VariantRequest;
import com.depottextile.catalog.dto.VariantResponse;
import com.depottextile.catalog.entity.Product;
import com.depottextile.catalog.mapper.CatalogMapperImpl;
import com.depottextile.catalog.repository.BrandRepository;
import com.depottextile.catalog.repository.CategoryRepository;
import com.depottextile.catalog.repository.ProductRepository;
import com.depottextile.catalog.repository.ProductVariantRepository;
import com.depottextile.shared.ConflictException;
import com.depottextile.shared.InvalidReferenceException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    private static final BigDecimal PURCHASE_PRICE = new BigDecimal("800.00");
    private static final BigDecimal SALE_PRICE = new BigDecimal("1500.00");

    @Mock
    private ProductRepository products;

    @Mock
    private ProductVariantRepository variants;

    @Mock
    private CategoryRepository categories;

    @Mock
    private BrandRepository brands;

    @Mock
    private ApplicationEventPublisher events;

    private ProductService service;

    @BeforeEach
    void createService() {
        service = new ProductService(products, variants, categories, brands, new CatalogMapperImpl(), events);
    }

    @Test
    void skipsGeneratedReferenceAndSkuAlreadyTakenByHand() {
        when(products.nextReferenceNumber()).thenReturn(7L, 8L);
        when(products.existsByReference("P-000007")).thenReturn(true);
        when(variants.existsBySku("P-000008-01")).thenReturn(true);
        when(products.saveAndFlush(any(Product.class))).thenAnswer(call -> call.getArgument(0));

        ProductResponse created = service.create(request(null, null, null));

        assertThat(created.reference()).isEqualTo("P-000008");
        assertThat(created.variants()).extracting(VariantResponse::sku).containsExactly("P-000008-02");
    }

    @Test
    void savesNothingWhenReferenceIsTaken() {
        when(products.existsByReference("TS-001")).thenReturn(true);

        assertThatThrownBy(() -> service.create(request("TS-001", null, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("catalog.product.reference-taken");
        verify(products, never()).saveAndFlush(any());
    }

    @Test
    void rejectsUnknownBrand() {
        UUID brandId = UUID.randomUUID();
        when(brands.findById(brandId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(request("TS-001", brandId, null)))
                .isInstanceOf(InvalidReferenceException.class)
                .hasMessage("catalog.brand.unknown");
    }

    @Test
    void rejectsVariantWhoseBarcodeIsTaken() {
        when(variants.existsByBarcode("6130000000017")).thenReturn(true);
        List<VariantRequest> requested = List.of(new VariantRequest("TS-001-M", "M", null, "6130000000017"));

        assertThatThrownBy(() -> service.create(request("TS-001", null, requested)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("catalog.variant.barcode-taken");
    }

    private static ProductRequest request(String reference, UUID brandId, List<VariantRequest> variants) {
        return new ProductRequest(UUID.randomUUID(), reference, "T-shirt coton", null, null, brandId,
                PURCHASE_PRICE, SALE_PRICE, 3, variants);
    }
}
