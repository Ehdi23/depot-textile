package com.depottextile.cash;

import java.math.BigDecimal;
import java.util.UUID;

public interface CashDesk {

    void requireOpenSession(UUID registerId);

    void lockOpenSession(UUID registerId);

    UUID recordSale(UUID registerId, BigDecimal cashKeptInDrawer, BigDecimal cardAmount);
}
