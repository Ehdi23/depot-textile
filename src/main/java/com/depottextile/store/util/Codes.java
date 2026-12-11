package com.depottextile.store.util;

import com.depottextile.shared.Texts;
import java.util.Locale;

public final class Codes {

    private Codes() {
    }

    public static String normalize(String code) {
        String trimmed = Texts.trimToNull(code);
        return trimmed == null ? null : trimmed.toUpperCase(Locale.ROOT);
    }
}
