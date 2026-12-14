package com.depottextile.sales.service;

import com.depottextile.cash.ClosingCheck;
import com.depottextile.sales.entity.SaleStatus;
import com.depottextile.sales.repository.SaleRepository;
import com.depottextile.shared.ConflictException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class HeldSalesClosingCheck implements ClosingCheck {

    private final SaleRepository sales;

    @Override
    public void beforeClosing(UUID registerId) {
        if (sales.existsByRegisterIdAndStatus(registerId, SaleStatus.HELD)) {
            throw new ConflictException("sales.sale.held-on-register");
        }
    }
}
