package com.depottextile.identity.service;

import com.depottextile.identity.config.DemoProperties;
import com.depottextile.identity.entity.AppUser;
import com.depottextile.identity.repository.AppUserRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Runs before the web server accepts a request: a login must never meet an account that is not ready. */
@Component
@Profile("demo")
@EnableConfigurationProperties(DemoProperties.class)
@RequiredArgsConstructor
public class DemoAccounts implements SmartInitializingSingleton {

    /** The value the demo data puts in place of a hash. Only these accounts are touched, never a real one. */
    static final String WAITING_FOR_ITS_PASSWORD = "set-at-startup";

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final DemoProperties properties;

    @Override
    public void afterSingletonsInstantiated() {
        properties.requireUsable();
        List<AppUser> accounts = users.findByPasswordHash(WAITING_FOR_ITS_PASSWORD);
        for (AppUser user : accounts) {
            user.changePasswordHash(passwordEncoder.encode(properties.password()));
            if (properties.hasPin()) {
                user.changePinHash(passwordEncoder.encode(properties.pin()));
            }
        }
        users.saveAll(accounts);
    }
}
