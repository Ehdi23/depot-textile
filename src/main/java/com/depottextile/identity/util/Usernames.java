package com.depottextile.identity.util;

import java.util.Locale;

public final class Usernames {

    private Usernames() {
    }

    public static String normalize(String username) {
        return username == null ? null : username.trim().toLowerCase(Locale.ROOT);
    }
}
