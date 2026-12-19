package com.studybloom.documents;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "document_pages")
public class DocumentPage {

    @Id
    private UUID id;

    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Column(name = "page_number", nullable = false)
    private int pageNumber;

    @Column(name = "extracted_text", nullable = false, columnDefinition = "TEXT")
    private String extractedText;

    protected DocumentPage() {}

    public DocumentPage(UUID documentId, int pageNumber, String extractedText) {
        this.id = UUID.randomUUID();
        this.documentId = documentId;
        this.pageNumber = pageNumber;
        this.extractedText = extractedText;
    }

    public UUID getId() { return id; }
    public UUID getDocumentId() { return documentId; }
    public int getPageNumber() { return pageNumber; }
    public String getExtractedText() { return extractedText; }
}
