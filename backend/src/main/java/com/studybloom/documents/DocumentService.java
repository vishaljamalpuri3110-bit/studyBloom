package com.studybloom.documents;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.ai.EmbeddingProvider;
import com.studybloom.common.AuditService;
import com.studybloom.common.OwnershipGuard;
import com.studybloom.common.RateLimiterService;
import com.studybloom.common.StudyBloomException;
import com.studybloom.curriculum.Subject;
import com.studybloom.curriculum.SubjectRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class DocumentService {

    private static final Set<String> VALID_DOC_TYPES = Set.of("SYLLABUS", "NOTES", "PYQ");

    public record DocumentSummaryDto(
            UUID id,
            UUID subjectId,
            String filename,
            String docType,
            long fileSizeBytes,
            int pageCount,
            String status,
            Instant createdAt
    ) {}

    public record DocumentDetailDto(
            UUID id,
            UUID subjectId,
            String filename,
            String docType,
            int pageCount,
            String status,
            List<PagePreviewDto> pages
    ) {}

    public record PagePreviewDto(int pageNumber, String text) {}

    private final UploadedDocumentRepository documentRepository;
    private final DocumentPageRepository pageRepository;
    private final DocumentChunkRepository chunkRepository;
    private final SubjectRepository subjectRepository;
    private final FileValidationService fileValidationService;
    private final PdfTextExtractor pdfTextExtractor;
    private final DocumentChunker chunker;
    private final EmbeddingProvider embeddingProvider;
    private final ObjectMapper objectMapper;
    private final OwnershipGuard ownershipGuard;
    private final RateLimiterService rateLimiter;
    private final AuditService auditService;

    public DocumentService(
            UploadedDocumentRepository documentRepository,
            DocumentPageRepository pageRepository,
            DocumentChunkRepository chunkRepository,
            SubjectRepository subjectRepository,
            FileValidationService fileValidationService,
            PdfTextExtractor pdfTextExtractor,
            DocumentChunker chunker,
            EmbeddingProvider embeddingProvider,
            ObjectMapper objectMapper,
            OwnershipGuard ownershipGuard,
            RateLimiterService rateLimiter,
            AuditService auditService
    ) {
        this.documentRepository = documentRepository;
        this.pageRepository = pageRepository;
        this.chunkRepository = chunkRepository;
        this.subjectRepository = subjectRepository;
        this.fileValidationService = fileValidationService;
        this.pdfTextExtractor = pdfTextExtractor;
        this.chunker = chunker;
        this.embeddingProvider = embeddingProvider;
        this.objectMapper = objectMapper;
        this.ownershipGuard = ownershipGuard;
        this.rateLimiter = rateLimiter;
        this.auditService = auditService;
    }

    @Transactional
    public DocumentSummaryDto uploadPdf(UUID userId, UUID subjectId, String docType, MultipartFile file) {
        rateLimiter.checkLimit("docs:upload:" + userId, 20, Duration.ofMinutes(15));

        String normalizedType = docType == null ? "" : docType.trim().toUpperCase();
        if (!VALID_DOC_TYPES.contains(normalizedType)) {
            throw StudyBloomException.badRequest("INVALID_DOC_TYPE", "Document type must be SYLLABUS, NOTES, or PYQ.");
        }

        Subject subject = subjectRepository.findById(subjectId)
                .orElseThrow(() -> StudyBloomException.notFound("Subject not found."));
        ownershipGuard.verifyOwner(subject.getUserId(), userId, "subject");

        FileValidationService.ValidatedUpload validated = fileValidationService.validatePdfUpload(file);
        UploadedDocument doc = documentRepository.save(new UploadedDocument(
                userId,
                subjectId,
                validated.safeFilename(),
                normalizedType,
                validated.mimeType(),
                validated.bytes().length
        ));

        List<PdfTextExtractor.ExtractedPage> pages = pdfTextExtractor.extractPages(validated.bytes());
        doc.setPageCount(pages.size());

        List<DocumentPage> pageEntities = pages.stream()
                .map(p -> new DocumentPage(doc.getId(), p.pageNumber(), p.text()))
                .toList();
        pageRepository.saveAll(pageEntities);

        List<DocumentChunker.TextChunk> chunks = chunker.chunkPages(pages);
        List<DocumentChunk> chunkEntities = chunks.stream()
                .map(c -> new DocumentChunk(
                        doc.getId(),
                        userId,
                        subjectId,
                        doc.getFilename(),
                        c.pageNumber(),
                        c.chunkIndex(),
                        c.text(),
                        serializeEmbedding(embeddingProvider.embed(c.text()))
                ))
                .toList();
        chunkRepository.saveAll(chunkEntities);

        doc.setStatus("EXTRACTED");
        documentRepository.save(doc);
        auditService.record(userId, "DOCUMENT_UPLOAD", "SUCCESS",
                normalizedType + " uploaded (" + doc.getPageCount() + " pages)");

        return toSummary(doc);
    }

    @Transactional(readOnly = true)
    public List<DocumentSummaryDto> listForStudent(UUID userId, UUID subjectId) {
        List<UploadedDocument> docs = subjectId != null
                ? documentRepository.findByUserIdAndSubjectIdOrderByCreatedAtDesc(userId, subjectId)
                : documentRepository.findByUserIdOrderByCreatedAtDesc(userId);
        return docs.stream().map(this::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public DocumentDetailDto getOwnedDocument(UUID userId, UUID documentId) {
        UploadedDocument doc = documentRepository.findById(documentId)
                .orElseThrow(() -> StudyBloomException.notFound("Document not found."));
        ownershipGuard.verifyOwner(doc.getUserId(), userId, "document");

        List<PagePreviewDto> pages = pageRepository.findByDocumentIdOrderByPageNumberAsc(doc.getId()).stream()
                .map(p -> new PagePreviewDto(p.getPageNumber(), p.getExtractedText()))
                .toList();
        return new DocumentDetailDto(doc.getId(), doc.getSubjectId(), doc.getFilename(),
                doc.getDocType(), doc.getPageCount(), doc.getStatus(), pages);
    }

    @Transactional
    public void deleteDocument(UUID userId, UUID documentId) {
        UploadedDocument doc = documentRepository.findById(documentId)
                .orElseThrow(() -> StudyBloomException.notFound("Document not found."));
        ownershipGuard.verifyOwner(doc.getUserId(), userId, "document");
        documentRepository.delete(doc);
        auditService.record(userId, "DOCUMENT_DELETE", "SUCCESS", "Deleted document " + doc.getId());
    }

    private DocumentSummaryDto toSummary(UploadedDocument d) {
        return new DocumentSummaryDto(
                d.getId(),
                d.getSubjectId(),
                d.getFilename(),
                d.getDocType(),
                d.getFileSizeBytes(),
                d.getPageCount(),
                d.getStatus(),
                d.getCreatedAt()
        );
    }

    private String serializeEmbedding(float[] vec) {
        try {
            return objectMapper.writeValueAsString(vec);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize embedding vector", ex);
        }
    }
}
