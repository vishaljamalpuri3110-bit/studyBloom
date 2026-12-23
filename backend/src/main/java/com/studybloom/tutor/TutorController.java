package com.studybloom.tutor;

import com.studybloom.ai.DiagramGeneratorAi;
import com.studybloom.identity.CurrentStudentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class TutorController {

    public record CreateConversationRequest(
            @NotNull UUID subjectId,
            UUID topicId,
            String mode,
            @Size(max = 200) String title
    ) {}

    public record SendMessageRequest(
            @NotBlank @Size(max = 4000) String content,
            String mode,
            boolean includeDiagram
    ) {}

    public record GenerateDiagramRequest(
            UUID topicId,
            @Size(max = 200) String topicTitle,
            String diagramType
    ) {}

    private final TutorService tutorService;
    private final CurrentStudentService currentStudentService;

    public TutorController(TutorService tutorService, CurrentStudentService currentStudentService) {
        this.tutorService = tutorService;
        this.currentStudentService = currentStudentService;
    }

    @GetMapping("/api/tutor/status")
    public Map<String, Object> status() {
        currentStudentService.requireUserId();
        return Map.of(
                "aiAvailable", tutorService.isAiAvailable(),
                "model", tutorService.activeModelName()
        );
    }

    @GetMapping("/api/tutor/conversations")
    public List<TutorService.ConversationDto> listConversations() {
        return tutorService.listConversations(currentStudentService.requireUserId());
    }

    @PostMapping("/api/tutor/conversations")
    @ResponseStatus(HttpStatus.CREATED)
    public TutorService.ConversationDto createConversation(@Valid @RequestBody CreateConversationRequest req) {
        return tutorService.createConversation(
                currentStudentService.requireUserId(), req.subjectId(), req.topicId(), req.mode(), req.title()
        );
    }

    @GetMapping("/api/tutor/conversations/{conversationId}/messages")
    public List<TutorService.MessageDto> getMessages(@PathVariable UUID conversationId) {
        return tutorService.getMessages(currentStudentService.requireUserId(), conversationId);
    }

    @PostMapping("/api/tutor/conversations/{conversationId}/messages")
    public TutorService.MessageDto sendMessage(
            @PathVariable UUID conversationId,
            @Valid @RequestBody SendMessageRequest req
    ) {
        return tutorService.sendMessage(
                currentStudentService.requireUserId(), conversationId, req.content(), req.mode(), req.includeDiagram()
        );
    }

    @PostMapping("/api/diagrams/generate")
    public DiagramGeneratorAi.DiagramResult generateDiagram(@Valid @RequestBody GenerateDiagramRequest req) {
        return tutorService.generateDiagram(
                currentStudentService.requireUserId(), req.topicId(), req.topicTitle(), req.diagramType()
        );
    }
}
