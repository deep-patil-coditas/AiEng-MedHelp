package com.aieng.medhelp.platform.kb.ingest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.aieng.medhelp.platform.api.DiseaseNames;
import com.aieng.medhelp.platform.api.DocumentType;
import com.aieng.medhelp.platform.config.MedHelpProperties;
import com.aieng.medhelp.platform.web.ApiException;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** Upload rules: metadata (PLAT-S10), format (PLAT-S11), size (PLAT-S12), in that order. */
@Component
public class UploadValidator {

    static final int MAX_TITLE = 200;
    static final int MAX_DISEASES = 10;
    static final int MAX_DISEASE = 100;
    static final int MAX_SOURCE = 300;
    static final int MIN_YEAR = 1900;
    private static final byte[] PDF_MAGIC = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    /** A validated upload; {@code diseases} normalised and de-duplicated, {@code source}/{@code year} nullable. */
    public record ValidUpload(String title, List<String> diseases, DocumentType type, String source, Integer year,
                              FileFormat format, byte[] bytes) {
    }

    private final Clock clock;
    private final long maxSize;

    UploadValidator(Clock clock, MedHelpProperties props) {
        this.clock = clock;
        this.maxSize = props.upload().maxSize().toBytes();
    }

    public ValidUpload validate(MultipartFile file, String title, List<String> diseases, String type, String source,
                                String year) {
        String t = title == null ? "" : title.strip();
        if (t.isEmpty() || t.length() > MAX_TITLE) {
            throw ApiException.validation("title must be 1.." + MAX_TITLE + " characters.");
        }
        List<String> names = normaliseDiseases(diseases);
        DocumentType docType = parseType(type);
        String src = source == null || source.isBlank() ? null : source.strip();
        if (src != null && src.length() > MAX_SOURCE) {
            throw ApiException.validation("source must be at most " + MAX_SOURCE + " characters.");
        }
        Integer y = parseYear(year);

        FileFormat format = FileFormat.fromFilename(file.getOriginalFilename())
                .orElseThrow(() -> ApiException.unsupportedFormat("Only .pdf, .txt and .md files are accepted."));
        checkContentType(format, file.getContentType());
        if (file.getSize() > maxSize) {
            throw ApiException.fileTooLarge("The file is larger than 10 MB.");
        }
        byte[] bytes = read(file);
        if (format == FileFormat.PDF && !startsWithPdfMagic(bytes)) {
            throw ApiException.unsupportedFormat("The file is not a valid PDF.");
        }
        return new ValidUpload(t, names, docType, src, y, format, bytes);
    }

    private static List<String> normaliseDiseases(List<String> raw) {
        if (raw == null || raw.isEmpty() || raw.size() > MAX_DISEASES) {
            throw ApiException.validation("diseases must have 1.." + MAX_DISEASES + " entries.");
        }
        Set<String> out = new LinkedHashSet<>();
        for (String d : raw) {
            String n = DiseaseNames.normalise(d);
            if (n == null || n.isEmpty() || n.length() > MAX_DISEASE) {
                throw ApiException.validation("diseases entries must be 1.." + MAX_DISEASE + " characters.");
            }
            out.add(n);
        }
        return new ArrayList<>(out);
    }

    private static DocumentType parseType(String type) {
        try {
            return DocumentType.valueOf(type == null ? "" : type.strip());
        } catch (IllegalArgumentException e) {
            throw ApiException.validation("type must be one of " + Arrays.toString(DocumentType.values()) + ".");
        }
    }

    private Integer parseYear(String year) {
        if (year == null || year.isBlank()) {
            return null;
        }
        int currentYear = clock.instant().atZone(ZoneOffset.UTC).getYear();
        try {
            int y = Integer.parseInt(year.strip());
            if (y >= MIN_YEAR && y <= currentYear) {
                return y;
            }
        } catch (NumberFormatException ignored) {
            // falls through to the validation error
        }
        throw ApiException.validation("year must be between " + MIN_YEAR + " and " + currentYear + ".");
    }

    private static void checkContentType(FileFormat format, String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return; // treated like application/octet-stream
        }
        MediaType type;
        try {
            type = MediaType.parseMediaType(contentType);
        } catch (InvalidMediaTypeException e) {
            throw ApiException.unsupportedFormat("Unsupported content type.");
        }
        String t = type.getType() + "/" + type.getSubtype();
        boolean ok = t.equals("application/octet-stream") || switch (format) {
            case PDF -> t.equals("application/pdf");
            case TXT -> t.equals("text/plain");
            case MD -> t.equals("text/markdown") || t.equals("text/plain");
        };
        if (!ok) {
            throw ApiException.unsupportedFormat("Content type " + t + " does not match the file extension.");
        }
    }

    private static boolean startsWithPdfMagic(byte[] bytes) {
        if (bytes.length < PDF_MAGIC.length) {
            return false;
        }
        return Arrays.equals(Arrays.copyOf(bytes, PDF_MAGIC.length), PDF_MAGIC);
    }

    private static byte[] read(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
