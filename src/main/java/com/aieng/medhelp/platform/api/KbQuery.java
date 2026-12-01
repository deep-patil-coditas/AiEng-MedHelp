package com.aieng.medhelp.platform.api;

/**
 * Knowledge-base search (PLAT-S50). {@code query} is required and non-blank; {@code disease}, {@code type},
 * {@code yearFrom} are optional filters; {@code topK} null means 5, otherwise 1..5.
 */
public record KbQuery(String query, String disease, DocumentType type, Integer yearFrom, Integer topK) {

    public static KbQuery of(String query) {
        return new KbQuery(query, null, null, null, null);
    }
}
