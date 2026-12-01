package com.aieng.medhelp.platform.kb.store;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import com.aieng.medhelp.platform.config.MedHelpProperties;
import org.springframework.stereotype.Component;

/** Temp file in the same directory + atomic move (PLAT-S08); a corrupt file fails loudly (spec §5). */
@Component
class FileVectorStorePersister implements VectorStorePersister {

    private final ChunkVectorStore store;
    private final Path path;

    FileVectorStorePersister(ChunkVectorStore store, MedHelpProperties props) {
        this.store = store;
        this.path = Path.of(props.vectorStore().path()).toAbsolutePath();
    }

    @Override
    public boolean load() {
        if (!Files.exists(path)) {
            return false;
        }
        try {
            store.load(path.toFile());
            return true;
        } catch (RuntimeException e) {
            throw new IllegalStateException("Vector store file " + path + " is unreadable. Fix or remove it; it was"
                    + " left unchanged so no uploads are lost.", e);
        }
    }

    @Override
    public void save() {
        try {
            Path dir = path.getParent();
            Files.createDirectories(dir);
            Path tmp = Files.createTempFile(dir, path.getFileName().toString(), ".tmp");
            try {
                store.save(tmp.toFile());
                try {
                    Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not save vector store file " + path, e);
        }
    }
}
