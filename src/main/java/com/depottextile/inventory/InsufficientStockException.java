package com.depottextile.inventory;

import com.depottextile.shared.ConflictException;

public class InsufficientStockException extends ConflictException {

    public InsufficientStockException(int available) {
        super("inventory.stock.insufficient", available);
    }
}
