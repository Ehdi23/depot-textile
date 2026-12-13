package com.depottextile.identity.repository;

import com.depottextile.identity.Role;
import com.depottextile.identity.entity.Access;
import com.depottextile.identity.entity.AppUser;
import com.depottextile.identity.entity.Credentials;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    Optional<AppUser> findByUsername(String username);

    @Query("""
            select new com.depottextile.identity.entity.Credentials(u.id, u.active, u.passwordHash, u.pinHash)
            from AppUser u where u.username = :username
            """)
    Optional<Credentials> findCredentialsByUsername(@Param("username") String username);

    @Query("select new com.depottextile.identity.entity.Access(u.active, u.role) from AppUser u where u.id = :id")
    Optional<Access> findAccessById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from AppUser u where u.id = :id")
    Optional<AppUser> lock(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from AppUser u where u.role = :role order by u.id")
    List<AppUser> lockByRole(@Param("role") Role role);

    List<AppUser> findByPasswordHash(String passwordHash);

    boolean existsByUsername(String username);

    long countByRoleAndActiveTrue(Role role);
}
