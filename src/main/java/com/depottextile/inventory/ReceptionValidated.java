package com.depottextile.inventory;

import java.util.UUID;

public record ReceptionValidated(UUID receptionId, UUID storeId, UUID userId, int pieces) {
}
