package com.studybloom.documents;

import com.studybloom.identity.AuthDtos;
import com.studybloom.identity.CurrentStudentService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final DocumentService documentService;
    private final CurrentStudentService currentStudentService;

    public DocumentController(DocumentService documentService, CurrentStudentService currentStudentService) {
        this.documentService = documentService;
        this.currentStudentService = currentStudentService;
    }

    @PostMapping("/upload")
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentService.DocumentSummaryDto upload(
            @RequestParam("subjectId") UUID subjectId,
            @RequestParam(value = "docType", defaultValue = "SYLLABUS") String docType,
            @RequestParam("file") MultipartFile file
    ) {
        return documentService.uploadPdf(currentStudentService.requireUserId(), subjectId, docType, file);
    }

    @GetMapping
    public List<DocumentService.DocumentSummaryDto> list(@RequestParam(value = "subjectId", required = false) UUID subjectId) {
        return documentService.listForStudent(currentStudentService.requireUserId(), subjectId);
    }

    @GetMapping("/{documentId}")
    public DocumentService.DocumentDetailDto getOne(@PathVariable UUID documentId) {
        return documentService.getOwnedDocument(currentStudentService.requireUserId(), documentId);
    }

    @DeleteMapping("/{documentId}")
    public AuthDtos.MessageResponse delete(@PathVariable UUID documentId) {
        documentService.deleteDocument(currentStudentService.requireUserId(), documentId);
        return new AuthDtos.MessageResponse("Document deleted.");
    }
}
