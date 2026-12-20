package com.depottextile.inventory;

import java.util.UUID;

public record ReceptionCancelled(UUID receptionId, UUID storeId, UUID userId) {
}
