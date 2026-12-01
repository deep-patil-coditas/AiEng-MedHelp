package com.aieng.medhelp.platform.registry;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import com.aieng.medhelp.platform.api.DiagnosisStatus;
import com.aieng.medhelp.platform.api.QueryType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

/** One audit entry (PLAT-S40). These are the only columns, so symptom text has nowhere to go (NFR-01). */
@Entity
@Table(name = "registry_entries")
class RegistryEntryEntity {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String username;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "query_type", nullable = false)
    private QueryType queryType;

    @Column(length = 100)
    private String disease;

    @Enumerated(EnumType.STRING)
    private DiagnosisStatus status;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "registry_cited_docs", joinColumns = @JoinColumn(name = "entry_id"))
    @Column(name = "doc_id", nullable = false)
    private Set<String> citedDocIds = new HashSet<>();

    protected RegistryEntryEntity() {
    }

    RegistryEntryEntity(String username, Instant createdAt, QueryType queryType, String disease,
                        DiagnosisStatus status, Set<String> citedDocIds) {
        this.id = UUID.randomUUID();
        this.username = username;
        this.createdAt = createdAt;
        this.queryType = queryType;
        this.disease = disease;
        this.status = status;
        this.citedDocIds = new HashSet<>(citedDocIds);
    }

    RegistryEntryView toView() {
        return new RegistryEntryView(id, username, createdAt, queryType, disease, new TreeSet<>(citedDocIds), status);
    }
}
