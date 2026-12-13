package com.depottextile.identity;

import java.util.UUID;

public record LoginFailed(UUID userIdOrNullWhenUnknown, boolean withPin) {
}
