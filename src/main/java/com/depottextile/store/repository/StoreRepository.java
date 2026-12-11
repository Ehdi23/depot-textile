package com.depottextile.store.repository;

import com.depottextile.store.entity.Store;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StoreRepository extends JpaRepository<Store, UUID> {

    boolean existsByCode(String code);
}
