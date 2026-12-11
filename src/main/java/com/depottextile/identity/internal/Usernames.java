package com.depottextile.identity.internal;

import java.util.Locale;

final class Usernames {

    private Usernames() {
    }

    static String normalize(String username) {
        return username == null ? null : username.trim().toLowerCase(Locale.ROOT);
    }
}
