package com.depottextile.cash;

import java.util.UUID;

public interface ClosingCheck {

    void beforeClosing(UUID registerId);
}
