package com.aieng.medhelp.platform.kb.ingest;

import java.util.Locale;
import java.util.Optional;

/** Accepted upload formats, by file extension (PLAT-S11). */
public enum FileFormat {
    PDF, TXT, MD;

    public static Optional<FileFormat> fromFilename(String filename) {
        if (filename == null) {
            return Optional.empty();
        }
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return Optional.empty();
        }
        return switch (filename.substring(dot + 1).toLowerCase(Locale.ROOT)) {
            case "pdf" -> Optional.of(PDF);
            case "txt" -> Optional.of(TXT);
            case "md" -> Optional.of(MD);
            default -> Optional.empty();
        };
    }
}
