package com.depottextile.identity.service;

import com.depottextile.identity.AccountChange;
import com.depottextile.identity.AccountChanged;
import com.depottextile.identity.CurrentUser;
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
import org.springframework.context.ApplicationEventPublisher;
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
    private final CurrentUser currentUser;
    private final ApplicationEventPublisher events;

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
        AppUser created = users.save(user);
        events.publishEvent(new AccountChanged(created.getId(), AccountChange.USER_CREATED, null,
                created.getRole().name(), currentUser.id()));
        return mapper.toResponse(created);
    }

    @Transactional
    public UserResponse update(UUID id, UserUpdateRequest request) {
        boolean staysAdministrator = request.active() && request.role() == Role.ADMIN;
        if (!staysAdministrator) {
            users.lockByRole(Role.ADMIN);
        }
        AppUser user = find(id);
        if (user.isActiveAdministrator() && !staysAdministrator && users.countByRoleAndActiveTrue(Role.ADMIN) <= 1) {
            throw new ConflictException("identity.user.last-administrator");
        }
        announceChanges(user, request);
        user.setDisplayName(request.displayName());
        user.setRole(request.role());
        user.setActive(request.active());
        return mapper.toResponse(user);
    }

    @Transactional
    public void changePassword(UUID id, PasswordRequest request) {
        find(id).changePasswordHash(passwordEncoder.encode(request.password()));
        events.publishEvent(AccountChanged.of(id, AccountChange.PASSWORD_CHANGED, currentUser.id()));
    }

    @Transactional
    public void changePin(UUID id, PinRequest request) {
        find(id).changePinHash(passwordEncoder.encode(request.pin()));
        events.publishEvent(AccountChanged.of(id, AccountChange.PIN_CHANGED, currentUser.id()));
    }

    private void announceChanges(AppUser user, UserUpdateRequest request) {
        if (user.getRole() != request.role()) {
            events.publishEvent(new AccountChanged(user.getId(), AccountChange.USER_ROLE_CHANGED,
                    user.getRole().name(), request.role().name(), currentUser.id()));
        }
        if (user.isActive() != request.active()) {
            AccountChange change = request.active() ? AccountChange.USER_REACTIVATED : AccountChange.USER_DEACTIVATED;
            events.publishEvent(AccountChanged.of(user.getId(), change, currentUser.id()));
        }
    }

    private AppUser find(UUID id) {
        return users.findById(id).orElseThrow(() -> new NotFoundException("identity.user.not-found"));
    }
}
