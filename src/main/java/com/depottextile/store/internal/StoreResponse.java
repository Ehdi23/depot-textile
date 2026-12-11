package com.depottextile.store.internal;

import java.util.UUID;

record StoreResponse(
        UUID id,
        String code,
        String name,
        String address,
        String phone,
        String receiptHeader,
        String receiptFooter,
        boolean active) {
}
