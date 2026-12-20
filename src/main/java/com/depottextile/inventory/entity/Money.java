package com.depottextile.inventory.entity;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class Money {

    private static final int DECIMALS = 2;

    private Money() {
    }

    static BigDecimal of(BigDecimal amount) {
        return amount == null ? null : amount.setScale(DECIMALS, RoundingMode.HALF_UP);
    }
}
