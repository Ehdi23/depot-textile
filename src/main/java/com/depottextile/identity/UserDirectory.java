package com.depottextile.identity;

import java.util.Optional;
import java.util.UUID;

public interface UserDirectory {

    Optional<String> displayNameOf(UUID userId);
}
