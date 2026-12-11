package com.depottextile.store.dto;

import java.util.UUID;

public record StoreResponse(
        UUID id,
        String code,
        String name,
        String address,
        String phone,
        String receiptHeader,
        String receiptFooter,
        boolean active) {
}
