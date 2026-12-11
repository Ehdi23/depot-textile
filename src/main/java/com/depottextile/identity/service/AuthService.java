package com.depottextile.identity.service;

import com.depottextile.identity.CurrentUser;
import com.depottextile.identity.Role;
import com.depottextile.identity.dto.LoginRequest;
import com.depottextile.identity.dto.PinLoginRequest;
import com.depottextile.identity.dto.SetupRequest;
import com.depottextile.identity.dto.TokenResponse;
import com.depottextile.identity.dto.UserResponse;
import com.depottextile.identity.entity.AppUser;
import com.depottextile.identity.entity.Installation;
import com.depottextile.identity.exception.InvalidCredentialsException;
import com.depottextile.identity.exception.TooManyAttemptsException;
import com.depottextile.identity.mapper.UserMapper;
import com.depottextile.identity.repository.AppUserRepository;
import com.depottextile.identity.repository.InstallationRepository;
import com.depottextile.shared.ConflictException;
import com.depottextile.shared.DomainException;
import com.depottextile.shared.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthService {

    private static final String SETUP_ALREADY_DONE = "identity.setup.already-done";

    private final AppUserRepository users;
    private final InstallationRepository installations;
    private final PasswordEncoder passwordEncoder;
    private final TokenIssuer tokens;
    private final UserMapper mapper;
    private final CurrentUser currentUser;
    private final Clock clock;

    @Transactional
    public UserResponse setUp(SetupRequest request) {
        if (users.count() > 0) {
            throw new ConflictException(SETUP_ALREADY_DONE);
        }
        String hash = passwordEncoder.encode(request.password());
        try {
            installations.saveAndFlush(new Installation(clock.instant()));
        } catch (DataIntegrityViolationException | PessimisticLockingFailureException anotherCallWon) {
            throw new ConflictException(SETUP_ALREADY_DONE);
        }
        return mapper.toResponse(users.save(new AppUser(request.username(), request.displayName(), hash, Role.ADMIN)));
    }

    @Transactional(noRollbackFor = DomainException.class)
    public TokenResponse logIn(LoginRequest request) {
        AppUser user = activeUser(request.username());
        return authenticate(user, request.password(), user.getPasswordHash());
    }

    @Transactional(noRollbackFor = DomainException.class)
    public TokenResponse logInWithPin(PinLoginRequest request) {
        AppUser user = activeUser(request.username());
        return authenticate(user, request.pin(), user.getPinHash());
    }

    public UserResponse me() {
        return users.findById(currentUser.id())
                .map(mapper::toResponse)
                .orElseThrow(() -> new NotFoundException("identity.user.not-found"));
    }

    private AppUser activeUser(String username) {
        return users.findByUsername(username)
                .filter(AppUser::isActive)
                .orElseThrow(InvalidCredentialsException::new);
    }

    private TokenResponse authenticate(AppUser user, String secret, String expectedHash) {
        Instant now = clock.instant();
        if (user.isLockedAt(now)) {
            throw new TooManyAttemptsException();
        }
        if (expectedHash == null || !passwordEncoder.matches(secret, expectedHash)) {
            user.registerFailedLogin(now);
            throw new InvalidCredentialsException();
        }
        user.registerSuccessfulLogin();
        return tokens.issue(user, now);
    }
}
