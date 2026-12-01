package com.aieng.medhelp.platform.kb.web;

import java.security.Principal;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import com.aieng.medhelp.platform.api.DiseaseNames;
import com.aieng.medhelp.platform.api.DocumentType;
import com.aieng.medhelp.platform.api.DocumentView;
import com.aieng.medhelp.platform.kb.DocumentIndexer;
import com.aieng.medhelp.platform.kb.NewDocument;
import com.aieng.medhelp.platform.kb.catalog.DocumentEntity;
import com.aieng.medhelp.platform.kb.catalog.DocumentRepository;
import com.aieng.medhelp.platform.kb.ingest.UploadValidator;
import com.aieng.medhelp.platform.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Knowledge-base document endpoints (PLAT-S10..S22). */
@RestController
@RequestMapping("/api/documents")
class DocumentController {

    private final UploadValidator validator;
    private final DocumentIndexer indexer;
    private final DocumentRepository documents;
    private final Clock clock;

    DocumentController(UploadValidator validator, DocumentIndexer indexer, DocumentRepository documents, Clock clock) {
        this.validator = validator;
        this.indexer = indexer;
        this.documents = documents;
        this.clock = clock;
    }

    /** Synchronous upload: 201 only after the chunks are stored and the file is saved (PLAT-S18). */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    DocumentView upload(@RequestPart("file") MultipartFile file,
                        @RequestParam(name = "title", required = false) String title,
                        @RequestParam(name = "diseases", required = false) List<String> diseases,
                        @RequestParam(name = "type", required = false) String type,
                        @RequestParam(name = "source", required = false) String source,
                        @RequestParam(name = "year", required = false) String year,
                        Principal principal) {
        UploadValidator.ValidUpload u = validator.validate(file, title, diseases, type, source, year);
        return indexer.index(new NewDocument(UUID.randomUUID().toString(), u.title(), u.diseases(), u.type(),
                u.source(), u.year(), principal.getName(), clock.instant(), u.format(), u.bytes()));
    }

    /** Metadata only, filtered by normalised disease and type, newest first then title (PLAT-S20). */
    @GetMapping
    List<DocumentView> list(@RequestParam(required = false) String disease,
                            @RequestParam(required = false) String type) {
        String d = DiseaseNames.normalise(disease);
        DocumentType t = parseType(type);
        return documents.findAll().stream()
                .map(DocumentEntity::toView)
                .filter(v -> d == null || d.isEmpty() || v.diseases().contains(d))
                .filter(v -> t == null || v.type() == t)
                .sorted(Comparator.comparing(DocumentView::uploadedAt).reversed().thenComparing(DocumentView::title))
                .toList();
    }

    @GetMapping("/{docId}")
    DocumentView get(@PathVariable String docId) {
        return documents.findById(docId).map(DocumentEntity::toView)
                .orElseThrow(() -> ApiException.documentNotFound(docId));
    }

    /** ADMIN only (secured in SecurityConfig). Registry entries citing the document are untouched (PLAT-S22). */
    @DeleteMapping("/{docId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable String docId) {
        if (!indexer.delete(docId)) {
            throw ApiException.documentNotFound(docId);
        }
    }

    private static DocumentType parseType(String type) {
        if (type == null || type.isBlank()) {
            return null;
        }
        try {
            return DocumentType.valueOf(type.strip());
        } catch (IllegalArgumentException e) {
            throw ApiException.validation("type must be RESEARCH or FACT.");
        }
    }
}
