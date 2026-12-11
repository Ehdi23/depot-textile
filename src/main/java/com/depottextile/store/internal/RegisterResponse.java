package com.depottextile.store.internal;

import java.util.UUID;

record RegisterResponse(UUID id, UUID storeId, String code, String name, boolean active) {
}
