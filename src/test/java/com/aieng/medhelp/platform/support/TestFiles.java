package com.aieng.medhelp.platform.support;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/** Upload files built at test time (D-session05-A2): no binaries in git. */
public final class TestFiles {

    public static final String LEPTOSPIROSIS_TITLE = "Leptospirosis fact sheet";
    public static final String LEPTOSPIROSIS_TERM = "weilsdisease";
    public static final String[] PDF_PAGE_KEYWORDS = {"alphakeyword", "betakeyword", "gammakeyword"};

    private TestFiles() {
    }

    /** The sample upload used in several tests (test.md "Sample upload"). */
    public static byte[] leptospirosisMd() {
        String md = """
                > SYNTHETIC test upload.

                # Leptospirosis

                ## Mortality

                Severe leptospirosis (weilsdisease) with pulmonary haemorrhage carries a case fatality of 27.4% in this synthetic cohort.

                ## Key symptoms

                Abrupt fever, myalgia (especially calves), conjunctival suffusion, jaundice and oliguria after freshwater exposure.

                ## Synonyms

                Weilsdisease; weilsdisease (icterohaemorrhagic leptospirosis).
                """;
        return md.getBytes(StandardCharsets.UTF_8);
    }

    /** Three pages: "page one/two/three" plus one keyword per page. */
    public static byte[] threePagePdf() {
        return pdf("page one " + PDF_PAGE_KEYWORDS[0], "page two " + PDF_PAGE_KEYWORDS[1],
                "page three " + PDF_PAGE_KEYWORDS[2]);
    }

    /** A PDF with one line of text per page. */
    public static byte[] pdf(String... pageTexts) {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (String text : pageTexts) {
                PDPage page = new PDPage(PDRectangle.A4);
                doc.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.beginText();
                    cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    cs.newLineAtOffset(72, 700);
                    cs.showText(text);
                    cs.endText();
                }
            }
            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** One page with a filled rectangle and no text. */
    public static byte[] imageOnlyPdf() {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.addRect(100, 100, 200, 200);
                cs.fill();
            }
            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** {@code size} bytes of printable ASCII text. */
    public static byte[] bytes(int size) {
        byte[] b = new byte[size];
        Arrays.fill(b, (byte) 'a');
        for (int i = 79; i < size; i += 80) {
            b[i] = '\n';
        }
        return b;
    }

    /** {@code "w1 w2 … wn"}. */
    public static String numberedWords(int n) {
        return IntStream.rangeClosed(1, n).mapToObj(i -> "w" + i).collect(Collectors.joining(" "));
    }
}
