package com.depottextile.store.dto;

import java.util.UUID;

public record RegisterResponse(UUID id, UUID storeId, String code, String name, boolean active) {
}
