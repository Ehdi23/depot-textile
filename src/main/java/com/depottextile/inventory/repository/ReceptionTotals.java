package com.depottextile.inventory.repository;

import java.util.UUID;

public interface ReceptionTotals {

    UUID getReceptionId();

    long getLineCount();

    long getAnnouncedQuantity();
}
