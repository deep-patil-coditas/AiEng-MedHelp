package com.aieng.medhelp.platform.kb.ingest;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.aieng.medhelp.platform.web.ApiException;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.reader.pdf.config.PdfDocumentReaderConfig;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Component;

/** Text extraction (PLAT-S13): TXT/MD as UTF-8 with LF line endings; PDF per page. Blank → 422. */
@Component
public class TextExtractor {

    /** Text of one page ({@code page} is 1-based for PDF, null for TXT/MD). */
    public record PageText(Integer page, String text) {
    }

    public List<PageText> extract(byte[] bytes, FileFormat format) {
        List<PageText> pages = format == FileFormat.PDF ? pdf(bytes) : List.of(new PageText(null, text(bytes)));
        if (pages.stream().allMatch(p -> p.text().isBlank())) {
            throw ApiException.noExtractableText();
        }
        return pages;
    }

    static String text(byte[] bytes) {
        String s = new String(bytes, StandardCharsets.UTF_8);
        if (s.startsWith("﻿")) {
            s = s.substring(1);
        }
        return s.replace("\r\n", "\n").replace('\r', '\n');
    }

    private static List<PageText> pdf(byte[] bytes) {
        PdfDocumentReaderConfig config = PdfDocumentReaderConfig.builder().withPagesPerDocument(1).build();
        List<Document> docs = new PagePdfDocumentReader(new ByteArrayResource(bytes), config).get();
        List<PageText> pages = new ArrayList<>();
        for (Document d : docs) {
            Object page = d.getMetadata().get(PagePdfDocumentReader.METADATA_START_PAGE_NUMBER);
            String text = d.getText() == null ? "" : d.getText().replace("\r\n", "\n").replace('\r', '\n');
            pages.add(new PageText(page instanceof Number n ? n.intValue() : null, text));
        }
        return pages;
    }
}
