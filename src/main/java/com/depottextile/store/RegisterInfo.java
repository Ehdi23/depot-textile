package com.depottextile.store;

import java.util.UUID;

public record RegisterInfo(UUID id, String code, String name, boolean active, StoreInfo store) {
}
