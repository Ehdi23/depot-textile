package com.depottextile.identity.service;

import com.depottextile.identity.UserDirectory;
import com.depottextile.identity.entity.AppUser;
import com.depottextile.identity.repository.AppUserRepository;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserDirectoryImpl implements UserDirectory {

    private final AppUserRepository users;

    @Override
    public Optional<String> displayNameOf(UUID userId) {
        return users.findById(userId).map(AppUser::getDisplayName);
    }
}
