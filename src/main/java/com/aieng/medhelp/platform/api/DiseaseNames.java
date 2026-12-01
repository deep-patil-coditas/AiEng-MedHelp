package com.aieng.medhelp.platform.api;

import java.util.Locale;
import java.util.regex.Pattern;

/** The single disease-name normalisation rule (PLAT-S19, FR-KB-10): trim, collapse whitespace, lower-case. */
public final class DiseaseNames {

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private DiseaseNames() {
    }

    /** Returns null for null input. No synonym expansion. */
    public static String normalise(String raw) {
        if (raw == null) {
            return null;
        }
        return WHITESPACE.matcher(raw.strip()).replaceAll(" ").toLowerCase(Locale.ROOT);
    }
}
