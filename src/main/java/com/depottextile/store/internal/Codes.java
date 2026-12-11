package com.depottextile.store.internal;

import com.depottextile.shared.Texts;
import java.util.Locale;

final class Codes {

    private Codes() {
    }

    static String normalize(String code) {
        String trimmed = Texts.trimToNull(code);
        return trimmed == null ? null : trimmed.toUpperCase(Locale.ROOT);
    }
}
