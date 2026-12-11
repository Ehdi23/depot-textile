package com.depottextile.identity.service;

import com.depottextile.identity.Role;
import com.depottextile.identity.dto.PasswordRequest;
import com.depottextile.identity.dto.PinRequest;
import com.depottextile.identity.dto.UserCreateRequest;
import com.depottextile.identity.dto.UserResponse;
import com.depottextile.identity.dto.UserUpdateRequest;
import com.depottextile.identity.entity.AppUser;
import com.depottextile.identity.mapper.UserMapper;
import com.depottextile.identity.repository.AppUserRepository;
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
public class UserService {

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper mapper;

    public Page<UserResponse> list(Pageable pageable) {
        return users.findAll(pageable).map(mapper::toResponse);
    }

    @Transactional
    public UserResponse create(UserCreateRequest request) {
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
    public UserResponse update(UUID id, UserUpdateRequest request) {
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
    public void changePassword(UUID id, PasswordRequest request) {
        find(id).changePasswordHash(passwordEncoder.encode(request.password()));
    }

    @Transactional
    public void changePin(UUID id, PinRequest request) {
        find(id).changePinHash(passwordEncoder.encode(request.pin()));
    }

    private AppUser find(UUID id) {
        return users.findById(id).orElseThrow(() -> new NotFoundException("identity.user.not-found"));
    }
}
