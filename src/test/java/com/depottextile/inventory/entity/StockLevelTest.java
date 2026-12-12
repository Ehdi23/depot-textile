package com.depottextile.inventory.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class StockLevelTest {

    private final StockLevel level = new StockLevel(UUID.randomUUID(), UUID.randomUUID());

    @Test
    void changeAddsTheDeltaAndAnswersTheQuantityLeft() {
        assertThat(level.change(5)).isEqualTo(5);
        assertThat(level.change(-2)).isEqualTo(3);

        assertThat(level.getQuantity()).isEqualTo(3);
    }
}
