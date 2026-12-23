package com.studybloom.tutor;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.ai.AiModelGateway;
import com.studybloom.ai.DiagramGeneratorAi;
import com.studybloom.ai.TutorAi;
import com.studybloom.common.OwnershipGuard;
import com.studybloom.common.StudyBloomException;
import com.studybloom.curriculum.Subject;
import com.studybloom.curriculum.SubjectRepository;
import com.studybloom.curriculum.Topic;
import com.studybloom.curriculum.TopicRepository;
import com.studybloom.gamification.GamificationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class TutorService {

    public record ConversationDto(
            UUID id,
            UUID subjectId,
            UUID topicId,
            String mode,
            String title,
            Instant updatedAt
    ) {}

    public record MessageDto(
            UUID id,
            String sender,
            String content,
            List<TutorAi.Citation> citations,
            String mermaidSyntax,
            String aiSource,
            Instant createdAt
    ) {}

    private final AiConversationRepository conversationRepository;
    private final AiMessageRepository messageRepository;
    private final SubjectRepository subjectRepository;
    private final TopicRepository topicRepository;
    private final RagRetrievalService retrievalService;
    private final TutorAi tutorAi;
    private final DiagramGeneratorAi diagramGeneratorAi;
    private final AiModelGateway aiModelGateway;
    private final GamificationService gamificationService;
    private final OwnershipGuard ownershipGuard;
    private final ObjectMapper objectMapper;

    public TutorService(
            AiConversationRepository conversationRepository,
            AiMessageRepository messageRepository,
            SubjectRepository subjectRepository,
            TopicRepository topicRepository,
            RagRetrievalService retrievalService,
            TutorAi tutorAi,
            DiagramGeneratorAi diagramGeneratorAi,
            AiModelGateway aiModelGateway,
            GamificationService gamificationService,
            OwnershipGuard ownershipGuard,
            ObjectMapper objectMapper
    ) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.subjectRepository = subjectRepository;
        this.topicRepository = topicRepository;
        this.retrievalService = retrievalService;
        this.tutorAi = tutorAi;
        this.diagramGeneratorAi = diagramGeneratorAi;
        this.aiModelGateway = aiModelGateway;
        this.gamificationService = gamificationService;
        this.ownershipGuard = ownershipGuard;
        this.objectMapper = objectMapper;
    }

    public boolean isAiAvailable() {
        return aiModelGateway.isAnyModelConfigured();
    }

    public String activeModelName() {
        return aiModelGateway.isGeminiConfigured() ? aiModelGateway.configuredGeminiModel() : "not-configured";
    }

    @Transactional
    public ConversationDto createConversation(UUID userId, UUID subjectId, UUID topicId, String mode, String title) {
        Subject subject = subjectRepository.findById(subjectId)
                .orElseThrow(() -> StudyBloomException.notFound("Subject not found."));
        ownershipGuard.verifyOwner(subject.getUserId(), userId, "subject");
        if (topicId != null) {
            Topic t = topicRepository.findById(topicId)
                    .orElseThrow(() -> StudyBloomException.notFound("Topic not found."));
            ownershipGuard.verifyOwner(t.getUserId(), userId, "topic");
        }

        String normalizedMode = "SOCRATIC".equalsIgnoreCase(mode) ? "SOCRATIC" : "EXPLAIN";
        String safeTitle = (title != null && !title.isBlank()) ? title.trim() : subject.getName() + " Tutor";
        AiConversation saved = conversationRepository.save(
                new AiConversation(userId, subjectId, topicId, normalizedMode, safeTitle)
        );
        return toConversationDto(saved);
    }

    @Transactional(readOnly = true)
    public List<ConversationDto> listConversations(UUID userId) {
        return conversationRepository.findByUserIdOrderByUpdatedAtDesc(userId).stream()
                .map(this::toConversationDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MessageDto> getMessages(UUID userId, UUID conversationId) {
        AiConversation conv = requireOwnedConversation(userId, conversationId);
        return messageRepository.findByConversationIdOrderByCreatedAtAsc(conv.getId()).stream()
                .map(this::toMessageDto)
                .toList();
    }

    @Transactional
    public MessageDto sendMessage(UUID userId, UUID conversationId, String content, String mode, boolean includeDiagram) {
        AiConversation conv = requireOwnedConversation(userId, conversationId);
        Subject subject = subjectRepository.findById(conv.getSubjectId())
                .orElseThrow(() -> StudyBloomException.notFound("Subject not found."));

        String effectiveMode = (mode != null && !mode.isBlank())
                ? ("SOCRATIC".equalsIgnoreCase(mode) ? "SOCRATIC" : "EXPLAIN")
                : conv.getMode();
        conv.setMode(effectiveMode);
        conv.touch();
        conversationRepository.save(conv);

        List<AiMessage> previous = messageRepository.findByConversationIdOrderByCreatedAtAsc(conv.getId());
        int fromIdx = Math.max(0, previous.size() - 8);
        List<TutorAi.ConversationTurn> history = previous.subList(fromIdx, previous.size()).stream()
                .map(m -> new TutorAi.ConversationTurn(m.getSender(), m.getContent()))
                .toList();

        messageRepository.save(new AiMessage(
                conv.getId(), "STUDENT", content.trim(), "[]", null, "USER"
        ));

        // Combine latest message with previous student turn when follow-up is short (e.g., "explain simpler")
        String retrievalQuery = content.trim();
        if (retrievalQuery.split("\\s+").length <= 5 && !history.isEmpty()) {
            String prevStudent = history.stream()
                    .filter(h -> "STUDENT".equalsIgnoreCase(h.sender()))
                    .reduce((first, second) -> second)
                    .map(TutorAi.ConversationTurn::content)
                    .orElse("");
            if (!prevStudent.isBlank()) {
                retrievalQuery = prevStudent + " " + retrievalQuery;
            }
        }

        // Single retrieval pass so prompt context and displayed citations always match identically
        List<TutorAi.Citation> richCitations = retrievalService.retrieveRichContext(userId, subject.getId(), retrievalQuery);
        List<TutorAi.Citation> uiCitations = richCitations.stream()
                .map(c -> new TutorAi.Citation(
                        c.filename(),
                        c.pageNumber(),
                        c.excerpt().length() > 360 ? c.excerpt().substring(0, 357).trim() + "..." : c.excerpt()
                ))
                .toList();

        TutorAi.TutorReply reply = tutorAi.reply(
                userId, subject.getName(), effectiveMode, content.trim(), richCitations, history, includeDiagram
        );

        String citationsJson = writeCitations(reply.grounded() ? uiCitations : List.of());
        AiMessage assistantMsg = messageRepository.save(new AiMessage(
                conv.getId(),
                "TUTOR",
                reply.content(),
                citationsJson,
                reply.mermaidSyntax(),
                reply.aiSource()
        ));

        if (!"UNAVAILABLE".equals(reply.aiSource())) {
            gamificationService.recordStudyActivity(userId, 5);
        }
        return toMessageDto(assistantMsg);
    }

    public DiagramGeneratorAi.DiagramResult generateDiagram(UUID userId, UUID topicId, String topicTitle, String diagramType) {
        String title = topicTitle;
        StringBuilder context = new StringBuilder();
        if (topicId != null) {
            Topic topic = topicRepository.findById(topicId)
                    .orElseThrow(() -> StudyBloomException.notFound("Topic not found."));
            ownershipGuard.verifyOwner(topic.getUserId(), userId, "topic");
            title = topic.getTitle();
            retrievalService.retrieveRichContext(userId, topic.getSubjectId(), topic.getTitle())
                    .forEach(c -> context.append(c.excerpt()).append("\n"));
        }
        return diagramGeneratorAi.generate(userId, title != null ? title : "Study Concept", diagramType, context.toString());
    }

    private AiConversation requireOwnedConversation(UUID userId, UUID conversationId) {
        AiConversation conv = conversationRepository.findById(conversationId)
                .orElseThrow(() -> StudyBloomException.notFound("Conversation not found."));
        ownershipGuard.verifyOwner(conv.getUserId(), userId, "conversation");
        return conv;
    }

    private ConversationDto toConversationDto(AiConversation c) {
        return new ConversationDto(c.getId(), c.getSubjectId(), c.getTopicId(), c.getMode(), c.getTitle(), c.getUpdatedAt());
    }

    private MessageDto toMessageDto(AiMessage m) {
        return new MessageDto(
                m.getId(), m.getSender(), m.getContent(), readCitations(m.getCitationsJson()),
                m.getMermaidSyntax(), m.getAiSource(), m.getCreatedAt()
        );
    }

    private String writeCitations(List<TutorAi.Citation> citations) {
        try {
            return objectMapper.writeValueAsString(citations);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private List<TutorAi.Citation> readCitations(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }
}
