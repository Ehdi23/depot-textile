package com.depottextile.identity.service;

import com.depottextile.identity.AccountChange;
import com.depottextile.identity.AccountChanged;
import com.depottextile.identity.AccountLocked;
import com.depottextile.identity.CurrentUser;
import com.depottextile.identity.LoginFailed;
import com.depottextile.identity.LoginSucceeded;
import com.depottextile.identity.Role;
import com.depottextile.identity.dto.LoginRequest;
import com.depottextile.identity.dto.PinLoginRequest;
import com.depottextile.identity.dto.SetupRequest;
import com.depottextile.identity.dto.TokenResponse;
import com.depottextile.identity.dto.UserResponse;
import com.depottextile.identity.entity.AppUser;
import com.depottextile.identity.entity.Credentials;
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
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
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
    private final ApplicationEventPublisher events;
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
        AppUser administrator = users.save(
                new AppUser(request.username(), request.displayName(), hash, Role.ADMIN));
        events.publishEvent(AccountChanged.of(administrator.getId(), AccountChange.FIRST_ADMINISTRATOR_CREATED,
                administrator.getId()));
        return mapper.toResponse(administrator);
    }

    @Transactional(noRollbackFor = DomainException.class)
    public TokenResponse logIn(LoginRequest request) {
        return authenticate(request.username(), request.password(), false);
    }

    @Transactional(noRollbackFor = DomainException.class)
    public TokenResponse logInWithPin(PinLoginRequest request) {
        return authenticate(request.username(), request.pin(), true);
    }

    public UserResponse me() {
        return users.findById(currentUser.id())
                .map(mapper::toResponse)
                .orElseThrow(() -> new NotFoundException("identity.user.not-found"));
    }

    /**
     * The slow hash comparison runs before the account row is locked. The lock makes attempts sent
     * at the same instant count one after the other: none is lost, and none waits for a hash.
     */
    private TokenResponse authenticate(String username, String secret, boolean withPin) {
        Credentials credentials = activeCredentials(username, withPin);
        String expectedHash = credentials.hashFor(withPin);
        boolean rightSecret = expectedHash != null && passwordEncoder.matches(secret, expectedHash);
        AppUser user = users.lock(credentials.userId()).orElseThrow(InvalidCredentialsException::new);
        Instant now = clock.instant();
        if (user.isLockedAt(now)) {
            events.publishEvent(new LoginFailed(user.getId(), withPin));
            throw new TooManyAttemptsException();
        }
        if (!rightSecret) {
            throw failedAttempt(user, withPin, now);
        }
        user.registerSuccessfulLogin();
        events.publishEvent(new LoginSucceeded(user.getId(), withPin));
        return tokens.issue(user, now);
    }

    private Credentials activeCredentials(String username, boolean withPin) {
        Optional<Credentials> credentials = users.findCredentialsByUsername(username);
        if (credentials.isEmpty() || !credentials.get().active()) {
            events.publishEvent(new LoginFailed(credentials.map(Credentials::userId).orElse(null), withPin));
            throw new InvalidCredentialsException();
        }
        return credentials.get();
    }

    private InvalidCredentialsException failedAttempt(AppUser user, boolean withPin, Instant now) {
        user.registerFailedLogin(now);
        events.publishEvent(new LoginFailed(user.getId(), withPin));
        if (user.isLockedAt(now)) {
            events.publishEvent(new AccountLocked(user.getId(), user.getLockedUntil()));
        }
        return new InvalidCredentialsException();
    }
}
