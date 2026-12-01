package com.aieng.medhelp.platform.web;

/** The 409 body: {@code {code, message, existingDocId}} (PLAT-S14). */
public record DuplicateApiError(String code, String message, String existingDocId) {
}
