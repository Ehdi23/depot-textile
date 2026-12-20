package com.depottextile.inventory;

import java.util.UUID;

public record ReceptionCreated(UUID receptionId, UUID storeId, UUID userId, String label) {
}
