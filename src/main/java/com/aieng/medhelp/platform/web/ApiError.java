package com.aieng.medhelp.platform.web;

/** Every error body: {@code {code, message}} (PLAT-S60). */
public record ApiError(String code, String message) {
}
