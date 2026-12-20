package com.depottextile.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.depottextile.catalog.dto.ProductRequest;
import com.depottextile.catalog.dto.ProductResponse;
import com.depottextile.shared.ConflictException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class ProductCreationTest {

    private static final ProductRequest REQUEST = new ProductRequest(UUID.randomUUID(), null, "T-shirt", null,
            null, null, new BigDecimal("800.00"), new BigDecimal("1500.00"), 3, null);

    @Mock
    private ProductService products;

    @InjectMocks
    private ProductCreation creation;

    @Test
    void answersWithTheProductItCreates() {
        ProductResponse created = response("P-000001");
        when(products.create(REQUEST)).thenReturn(created);

        assertThat(creation.create(REQUEST)).isSameAs(created);
        verify(products, never()).createdBy(REQUEST.requestId());
    }

    @Test
    void answersWithTheProductOfTheCallThatWonTheRaceForTheSameRequestId() {
        ProductResponse first = response("P-000001");
        when(products.create(REQUEST)).thenThrow(new DataIntegrityViolationException("uq_product_request"));
        when(products.createdBy(REQUEST.requestId())).thenReturn(Optional.of(first));

        assertThat(creation.create(REQUEST)).isSameAs(first);
    }

    @Test
    void answersWithTheFirstProductWhenItsOwnReferenceIsWhatRefusesTheRepeat() {
        ProductResponse first = response("TS-001");
        when(products.create(REQUEST)).thenThrow(new ConflictException("catalog.product.reference-taken", "TS-001"));
        when(products.createdBy(REQUEST.requestId())).thenReturn(Optional.of(first));

        assertThat(creation.create(REQUEST)).isSameAs(first);
    }

    @Test
    void keepsTheRefusalOfAReferenceTakenByAnotherProduct() {
        ConflictException taken = new ConflictException("catalog.product.reference-taken", "TS-001");
        when(products.create(REQUEST)).thenThrow(taken);
        when(products.createdBy(REQUEST.requestId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> creation.create(REQUEST)).isSameAs(taken);
    }

    @Test
    void keepsTheConflictWhenNoProductCarriesTheRequestId() {
        DataIntegrityViolationException conflict = new DataIntegrityViolationException("uq_product_reference");
        when(products.create(REQUEST)).thenThrow(conflict);
        when(products.createdBy(REQUEST.requestId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> creation.create(REQUEST)).isSameAs(conflict);
    }

    private static ProductResponse response(String reference) {
        return new ProductResponse(UUID.randomUUID(), reference, "T-shirt", null, null, null,
                new BigDecimal("800.00"), new BigDecimal("1500.00"), 3, true, List.of(), null, null);
    }
}
