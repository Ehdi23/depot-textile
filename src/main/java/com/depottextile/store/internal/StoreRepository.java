package com.depottextile.store.internal;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface StoreRepository extends JpaRepository<Store, UUID> {

    boolean existsByCode(String code);
}
