package com.depottextile.store;

import java.util.UUID;

public record StoreInfo(
        UUID id,
        String code,
        String name,
        String address,
        String phone,
        String receiptHeader,
        String receiptFooter,
        boolean active) {
}
