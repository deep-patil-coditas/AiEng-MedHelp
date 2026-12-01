package com.aieng.medhelp.platform.registry;

import java.util.List;

/** Paged response (PLAT-S43). */
public record RegistryPage(List<RegistryEntryView> content, int page, int size, long totalElements, int totalPages) {
}
