package com.aieng.medhelp.platform.kb.seed;

import java.time.Clock;
import java.time.Instant;

import com.aieng.medhelp.platform.api.DiseaseNames;
import com.aieng.medhelp.platform.config.MedHelpProperties;
import com.aieng.medhelp.platform.kb.DocumentIndexer;
import com.aieng.medhelp.platform.kb.NewDocument;
import com.aieng.medhelp.platform.kb.catalog.CatalogRebuilder;
import com.aieng.medhelp.platform.kb.catalog.DocumentRepository;
import com.aieng.medhelp.platform.kb.ingest.FileFormat;
import com.aieng.medhelp.platform.kb.store.VectorStorePersister;
import com.aieng.medhelp.platform.web.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Startup order (PLAT-S07): load the store file → rebuild the catalog from chunk metadata → index seed entries
 * missing from the catalog (owner {@code seed}, one shared {@code uploadedAt}) → save once if anything changed.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class SeedLoader implements ApplicationRunner {

    static final String SEED_OWNER = "seed";

    private static final Logger log = LoggerFactory.getLogger(SeedLoader.class);

    private final VectorStorePersister persister;
    private final CatalogRebuilder rebuilder;
    private final DocumentRepository documents;
    private final DocumentIndexer indexer;
    private final SeedManifest manifest;
    private final MedHelpProperties props;
    private final Clock clock;

    SeedLoader(VectorStorePersister persister, CatalogRebuilder rebuilder, DocumentRepository documents,
               DocumentIndexer indexer, SeedManifest manifest, MedHelpProperties props, Clock clock) {
        this.persister = persister;
        this.rebuilder = rebuilder;
        this.documents = documents;
        this.indexer = indexer;
        this.manifest = manifest;
        this.props = props;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        persister.load();
        int rebuilt = rebuilder.rebuild();
        int indexed = 0;
        if (props.seed().enabled()) {
            Instant now = clock.instant();
            for (SeedManifest.SeedEntry e : manifest.entries()) {
                if (documents.existsById(e.docId())) {
                    continue;
                }
                FileFormat format = FileFormat.fromFilename(e.path())
                        .orElseThrow(() -> new IllegalStateException("Unsupported seed file: " + e.path()));
                try {
                    indexer.index(new NewDocument(e.docId(), e.title(),
                            e.diseases().stream().map(DiseaseNames::normalise).distinct().toList(), e.type(),
                            e.source(), e.year(), SEED_OWNER, now, format, SeedManifest.bytes(e.path())), false);
                    indexed++;
                } catch (ApiException.DuplicateDocumentException dup) {
                    log.warn("Seed {} skipped: identical content already indexed as {}", e.docId(), dup.existingDocId());
                }
            }
        }
        if (indexed > 0) {
            indexer.save();
        }
        log.info("Knowledge base ready: {} documents rebuilt from the store file, {} seed documents indexed",
                rebuilt, indexed);
    }
}
