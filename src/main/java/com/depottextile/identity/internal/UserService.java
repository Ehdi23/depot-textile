package com.depottextile.identity.internal;

import com.depottextile.identity.Role;
import com.depottextile.shared.ConflictException;
import com.depottextile.shared.NotFoundException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class UserService {

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper mapper;

    Page<UserResponse> list(Pageable pageable) {
        return users.findAll(pageable).map(mapper::toResponse);
    }

    @Transactional
    UserResponse create(UserCreateRequest request) {
        if (users.existsByUsername(request.username())) {
            throw new ConflictException("identity.user.username-taken", request.username());
        }
        AppUser user = new AppUser(request.username(), request.displayName(),
                passwordEncoder.encode(request.password()), request.role());
        if (request.pin() != null) {
            user.changePinHash(passwordEncoder.encode(request.pin()));
        }
        return mapper.toResponse(users.save(user));
    }

    @Transactional
    UserResponse update(UUID id, UserUpdateRequest request) {
        AppUser user = find(id);
        boolean staysAdministrator = request.active() && request.role() == Role.ADMIN;
        if (user.isActiveAdministrator() && !staysAdministrator && users.countByRoleAndActiveTrue(Role.ADMIN) <= 1) {
            throw new ConflictException("identity.user.last-administrator");
        }
        user.setDisplayName(request.displayName());
        user.setRole(request.role());
        user.setActive(request.active());
        return mapper.toResponse(user);
    }

    @Transactional
    void changePassword(UUID id, PasswordRequest request) {
        find(id).changePasswordHash(passwordEncoder.encode(request.password()));
    }

    @Transactional
    void changePin(UUID id, PinRequest request) {
        find(id).changePinHash(passwordEncoder.encode(request.pin()));
    }

    private AppUser find(UUID id) {
        return users.findById(id).orElseThrow(() -> new NotFoundException("identity.user.not-found"));
    }
}
