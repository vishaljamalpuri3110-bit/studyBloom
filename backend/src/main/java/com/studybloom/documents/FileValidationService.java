package com.studybloom.documents;

import com.studybloom.common.StudyBloomException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Paths;
import java.util.Set;

@Service
public class FileValidationService {

    public static final long MAX_FILE_BYTES = 15L * 1024L * 1024L;

    private static final Set<String> ALLOWED_PDF_MIMES = Set.of(
            "application/pdf",
            "application/x-pdf",
            "application/octet-stream"
    );

    public record ValidatedUpload(String safeFilename, String mimeType, byte[] bytes) {}

    public ValidatedUpload validatePdfUpload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw StudyBloomException.badRequest("EMPTY_FILE", "Please select a PDF file to upload.");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw StudyBloomException.badRequest("FILE_TOO_LARGE", "Uploaded file exceeds the 15MB limit.");
        }

        String safeName = sanitizeFilename(file.getOriginalFilename());
        if (!safeName.toLowerCase().endsWith(".pdf")) {
            throw StudyBloomException.badRequest("INVALID_FILE_TYPE", "Only PDF documents (.pdf) are supported here.");
        }

        String contentType = file.getContentType() != null ? file.getContentType().toLowerCase() : "application/pdf";
        if (!ALLOWED_PDF_MIMES.contains(contentType)) {
            throw StudyBloomException.badRequest("INVALID_MIME_TYPE", "Unsupported file MIME type: " + contentType);
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw StudyBloomException.badRequest("FILE_READ_ERROR", "Could not read uploaded file.");
        }

        if (!hasPdfMagicHeader(bytes)) {
            throw StudyBloomException.badRequest("INVALID_FILE_SIGNATURE",
                    "File signature does not match a valid PDF document.");
        }

        return new ValidatedUpload(safeName, "application/pdf", bytes);
    }

    public String sanitizeFilename(String original) {
        if (original == null || original.isBlank()) {
            return "document.pdf";
        }
        String base = Paths.get(original).getFileName().toString();
        String cleaned = base.replaceAll("[^A-Za-z0-9._\\- ]", "_").trim();
        if (cleaned.isBlank() || cleaned.startsWith(".")) {
            return "document.pdf";
        }
        return cleaned.length() > 180 ? cleaned.substring(0, 180) : cleaned;
    }

    private boolean hasPdfMagicHeader(byte[] bytes) {
        if (bytes.length < 5) return false;
        // Allow optional leading whitespace/BOM before %PDF-
        int limit = Math.min(bytes.length - 5, 32);
        for (int i = 0; i <= limit; i++) {
            if (bytes[i] == '%'
                    && bytes[i + 1] == 'P'
                    && bytes[i + 2] == 'D'
                    && bytes[i + 3] == 'F'
                    && bytes[i + 4] == '-') {
                return true;
            }
        }
        return false;
    }
}
