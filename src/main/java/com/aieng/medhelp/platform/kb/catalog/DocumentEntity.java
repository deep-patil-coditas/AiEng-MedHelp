package com.aieng.medhelp.platform.kb.catalog;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.aieng.medhelp.platform.api.DocumentType;
import com.aieng.medhelp.platform.api.DocumentView;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

/** One catalog row per document, rebuilt from chunk metadata at startup (PLAT-S07). */
@Entity
@Table(name = "documents")
public class DocumentEntity {

    @Id
    @Column(name = "doc_id")
    private String docId;

    @Column(nullable = false, length = 200)
    private String title;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "document_diseases", joinColumns = @JoinColumn(name = "doc_id"))
    @OrderColumn(name = "position")
    @Column(name = "disease", nullable = false, length = 100)
    private List<String> diseases = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DocumentType type;

    @Column(length = 300)
    private String source;

    @Column(name = "publication_year")
    private Integer year;

    @Column(name = "uploaded_by", nullable = false)
    private String uploadedBy;

    @Column(name = "uploaded_at", nullable = false)
    private Instant uploadedAt;

    @Column(name = "chunk_count", nullable = false)
    private int chunkCount;

    @Column(name = "content_hash", nullable = false, unique = true, length = 64)
    private String contentHash;

    protected DocumentEntity() {
    }

    public static DocumentEntity of(DocumentView v) {
        DocumentEntity e = new DocumentEntity();
        e.docId = v.docId();
        e.title = v.title();
        e.diseases = new ArrayList<>(v.diseases());
        e.type = v.type();
        e.source = v.source();
        e.year = v.year();
        e.uploadedBy = v.uploadedBy();
        e.uploadedAt = v.uploadedAt();
        e.chunkCount = v.chunkCount();
        e.contentHash = v.contentHash();
        return e;
    }

    public DocumentView toView() {
        return new DocumentView(docId, title, List.copyOf(diseases), type, source, year, uploadedBy, uploadedAt,
                chunkCount, contentHash);
    }

    public String getDocId() {
        return docId;
    }
}
