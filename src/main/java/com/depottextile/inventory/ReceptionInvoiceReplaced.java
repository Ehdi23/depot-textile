package com.depottextile.inventory;

import java.util.UUID;

public record ReceptionInvoiceReplaced(UUID receptionId, UUID storeId, UUID userId, int linesBefore, int linesAfter) {
}
