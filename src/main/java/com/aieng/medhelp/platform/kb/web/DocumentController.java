package com.aieng.medhelp.platform.kb.web;

import java.security.Principal;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

import com.aieng.medhelp.platform.api.DocumentView;
import com.aieng.medhelp.platform.kb.DocumentIndexer;
import com.aieng.medhelp.platform.kb.NewDocument;
import com.aieng.medhelp.platform.kb.ingest.UploadValidator;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
    private final Clock clock;

    DocumentController(UploadValidator validator, DocumentIndexer indexer, Clock clock) {
        this.validator = validator;
        this.indexer = indexer;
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
}
