package com.studybloom.documents;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "document_chunks")
public class DocumentChunk {

    @Id
    private UUID id;

    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(nullable = false, length = 255)
    private String filename;

    @Column(name = "page_number", nullable = false)
    private int pageNumber;

    @Column(name = "chunk_index", nullable = false)
    private int chunkIndex;

    @Column(name = "chunk_text", nullable = false, columnDefinition = "TEXT")
    private String chunkText;

    @Column(name = "embedding_json", nullable = false, columnDefinition = "TEXT")
    private String embeddingJson;

    protected DocumentChunk() {}

    public DocumentChunk(
            UUID documentId,
            UUID userId,
            UUID subjectId,
            String filename,
            int pageNumber,
            int chunkIndex,
            String chunkText,
            String embeddingJson
    ) {
        this.id = UUID.randomUUID();
        this.documentId = documentId;
        this.userId = userId;
        this.subjectId = subjectId;
        this.filename = filename;
        this.pageNumber = pageNumber;
        this.chunkIndex = chunkIndex;
        this.chunkText = chunkText;
        this.embeddingJson = embeddingJson;
    }

    public UUID getId() { return id; }
    public UUID getDocumentId() { return documentId; }
    public UUID getUserId() { return userId; }
    public UUID getSubjectId() { return subjectId; }
    public String getFilename() { return filename; }
    public int getPageNumber() { return pageNumber; }
    public int getChunkIndex() { return chunkIndex; }
    public String getChunkText() { return chunkText; }
    public String getEmbeddingJson() { return embeddingJson; }
}
