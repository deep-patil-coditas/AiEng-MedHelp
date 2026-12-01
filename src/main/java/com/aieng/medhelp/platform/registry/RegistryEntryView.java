package com.aieng.medhelp.platform.registry;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import com.aieng.medhelp.platform.api.DiagnosisStatus;
import com.aieng.medhelp.platform.api.QueryType;

/** A registry entry as returned by {@code GET /api/registry} (spec §4). */
public record RegistryEntryView(UUID id, String username, Instant timestamp, QueryType queryType, String disease,
                                Set<String> citedDocIds, DiagnosisStatus status) {
}
