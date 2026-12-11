package com.depottextile.store;

import java.util.Optional;
import java.util.UUID;

public interface StoreDirectory {

    Optional<StoreInfo> findStore(UUID storeId);

    Optional<RegisterInfo> findRegister(UUID registerId);
}
