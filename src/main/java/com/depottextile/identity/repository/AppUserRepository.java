package com.depottextile.identity.repository;

import com.depottextile.identity.Role;
import com.depottextile.identity.entity.AppUser;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    Optional<AppUser> findByUsername(String username);

    List<AppUser> findByPasswordHash(String passwordHash);

    boolean existsByUsername(String username);

    long countByRoleAndActiveTrue(Role role);
}
