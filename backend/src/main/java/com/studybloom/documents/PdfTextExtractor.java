package com.studybloom.documents;

import com.studybloom.common.StudyBloomException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Service
public class PdfTextExtractor {

    public record ExtractedPage(int pageNumber, String text) {}

    private static final Pattern PAGE_MARKER_LINE = Pattern.compile(
            "(?im)^\\s*(?:page\\s*\\d+(?:\\s*(?:of|/)\\s*\\d+)?|\\d{1,4})\\s*$"
    );

    public List<ExtractedPage> extractPages(byte[] pdfBytes) {
        try (PDDocument doc = Loader.loadPDF(pdfBytes)) {
            if (doc.isEncrypted()) {
                throw StudyBloomException.badRequest("ENCRYPTED_PDF",
                        "Password-protected PDFs are not supported. Please upload an unlocked PDF.");
            }
            int totalPages = doc.getNumberOfPages();
            if (totalPages == 0) {
                throw StudyBloomException.badRequest("EMPTY_PDF", "The uploaded PDF contains no pages.");
            }

            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            stripper.setWordSeparator(" ");
            stripper.setLineSeparator("\n");
            stripper.setParagraphEnd("\n\n");

            List<ExtractedPage> pages = new ArrayList<>(totalPages);
            for (int page = 1; page <= totalPages; page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                String raw = stripper.getText(doc);
                String cleaned = cleanExtractedPageText(raw);
                pages.add(new ExtractedPage(page, cleaned));
            }
            return pages;
        } catch (StudyBloomException ex) {
            throw ex;
        } catch (IOException ex) {
            throw StudyBloomException.badRequest("PDF_PARSE_FAILED",
                    "Could not extract text from the uploaded PDF.");
        }
    }

    public static String cleanExtractedPageText(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String text = raw.replace("\u0000", "")
                .replace("\r\n", "\n")
                .replace("\r", "\n");

        // Rejoin hyphenated line breaks like "compu-\ntation" -> "computation"
        text = text.replaceAll("([A-Za-z])\\-\\s*\\n([a-z])", "$1$2");

        // Insert missing space on Camel/boundary joins from tight PDF spans where safe? No, keep identifiers intact,
        // just normalize multiple spaces/tabs on each line and drop standalone page numbers.
        String[] lines = text.split("\n");
        StringBuilder out = new StringBuilder(text.length());
        for (String line : lines) {
            String normalizedLine = line.replaceAll("[ \\t\\u00A0]+", " ").trim();
            if (normalizedLine.isEmpty()) {
                if (out.length() > 0 && !out.toString().endsWith("\n\n")) {
                    out.append('\n');
                }
                continue;
            }
            if (PAGE_MARKER_LINE.matcher(normalizedLine).matches()) {
                continue;
            }
            if (out.length() > 0 && out.charAt(out.length() - 1) != '\n') {
                out.append('\n');
            }
            out.append(normalizedLine);
        }
        return out.toString().replaceAll("\\n{3,}", "\n\n").trim();
    }
}
