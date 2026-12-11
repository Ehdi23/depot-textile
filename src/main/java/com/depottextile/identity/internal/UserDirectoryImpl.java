package com.depottextile.identity.internal;

import com.depottextile.identity.UserDirectory;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class UserDirectoryImpl implements UserDirectory {

    private final AppUserRepository users;

    @Override
    public Optional<String> displayNameOf(UUID userId) {
        return users.findById(userId).map(AppUser::getDisplayName);
    }
}
