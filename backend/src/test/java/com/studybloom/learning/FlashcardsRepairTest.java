package com.studybloom.learning;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.ai.AiModelGateway;
import com.studybloom.ai.ContentGeneratorAi;
import com.studybloom.curriculum.CurriculumDtos;
import jakarta.servlet.http.Cookie;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FlashcardsRepairTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FlashcardRepository flashcardRepository;

    @Autowired
    private FlashcardReviewRepository reviewRepository;

    @MockitoBean
    private AiModelGateway aiGateway;

    @Test
    void syllabusStateTransitionsFromNoSyllabusToDraftToApprovedToCardsDueToUpToDate() throws Exception {
        Cookie student = registerStudent("fc.states@example.com", "StateUser");
        UUID subjectId = createSubject(student, "Computer Network", "CS306");

        // 1. No syllabus uploaded yet
        mockMvc.perform(get("/api/flashcards/status?subjectId=" + subjectId).cookie(student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("NO_SYLLABUS"))
                .andExpect(jsonPath("$.approvedTopicCount").value(0))
                .andExpect(jsonPath("$.totalCardCount").value(0));

        // 2. Upload & decompose syllabus -> DRAFT_PENDING_APPROVAL (topics excluded until approved)
        byte[] pdf = buildPdf(List.of(
                "Unit 1: Network Layer",
                "OSI Reference Model",
                "TCP Three-Way Handshake"
        ));
        UUID docId = uploadPdf(student, subjectId, "SYLLABUS", "cn-syllabus.pdf", pdf);
        when(aiGateway.isAnyModelConfigured()).thenReturn(false);
        when(aiGateway.generateAttempt(any(), any(), any(), any(), anyBoolean()))
                .thenReturn(new AiModelGateway.AiAttempt(java.util.Optional.empty(), "AI_UNCONFIGURED", "GEMINI_API_KEY missing."));
        when(aiGateway.generate(any(), any(), any(), any(), anyBoolean()))
                .thenReturn(java.util.Optional.empty());

        MvcResult decompRes = mockMvc.perform(post("/api/syllabi/decompose")
                        .cookie(student).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CurriculumDtos.DecomposeSyllabusRequest(subjectId, docId))))
                .andExpect(status().isCreated())
                .andReturn();
        String draftId = objectMapper.readTree(decompRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/api/flashcards/status?subjectId=" + subjectId).cookie(student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("DRAFT_PENDING_APPROVAL"))
                .andExpect(jsonPath("$.draftSyllabusId").value(draftId))
                .andExpect(jsonPath("$.approvedTopicCount").value(0));

        // Generating while still DRAFT returns explicit actionable error referencing approval
        mockMvc.perform(post("/api/flashcards/generate-subject/" + subjectId + "/batch")
                        .cookie(student).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("NO_TOPICS"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("not approved yet")));

        // 3. Approve syllabus -> APPROVED_NO_CARDS
        mockMvc.perform(post("/api/syllabi/" + draftId + "/approve")
                        .cookie(student).with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/flashcards/status?subjectId=" + subjectId).cookie(student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("APPROVED_NO_CARDS"))
                .andExpect(jsonPath("$.approvedTopicCount").value(2))
                .andExpect(jsonPath("$.uncoveredTopicCount").value(2))
                .andExpect(jsonPath("$.aiConfigured").value(false));

        // 4. Generate batch with missing GEMINI_API_KEY -> labelled TEMPLATE (never masqueraded as AI)
        MvcResult batchRes = mockMvc.perform(post("/api/flashcards/generate-subject/" + subjectId + "/batch")
                        .cookie(student).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.aiSource").value("TEMPLATE"))
                .andExpect(jsonPath("$.warningMessage").isNotEmpty())
                .andExpect(jsonPath("$.uncoveredTopicsRemaining").value(0))
                .andReturn();

        JsonNode created = objectMapper.readTree(batchRes.getResponse().getContentAsString()).get("created");
        assertThat(created.size()).isGreaterThan(0);
        assertThat(created.get(0).get("sourceType").asText()).isEqualTo("TEMPLATE");

        // Status transitions to CARDS_DUE
        mockMvc.perform(get("/api/flashcards/status?subjectId=" + subjectId).cookie(student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("CARDS_DUE"))
                .andExpect(jsonPath("$.dueCardCount").value(created.size()))
                .andExpect(jsonPath("$.uncoveredTopicCount").value(0));

        // 5. Rate all due cards GOOD -> CARDS_UP_TO_DATE and reviewedAt persisted
        for (JsonNode card : created) {
            mockMvc.perform(post("/api/flashcards/" + card.get("id").asText() + "/review")
                            .cookie(student).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"rating\":\"GOOD\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.repetition").value(1))
                    .andExpect(jsonPath("$.intervalDays").value(1))
                    .andExpect(jsonPath("$.lastRating").value("GOOD"))
                    .andExpect(jsonPath("$.reviewedAt").isNotEmpty());
        }

        mockMvc.perform(get("/api/flashcards/status?subjectId=" + subjectId).cookie(student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("CARDS_UP_TO_DATE"))
                .andExpect(jsonPath("$.dueCardCount").value(0))
                .andExpect(jsonPath("$.reviewedCardCount").value(created.size()))
                .andExpect(jsonPath("$.nextUpcomingReviewAt").isNotEmpty());
    }

    @Test
    void batchGenerationCoversMoreThanFourTopicsAcrossSequentialRunsAndCitesUploadedNotes() throws Exception {
        Cookie student = registerStudent("fc.batch7@example.com", "BatchUser");
        UUID subjectId = createSubject(student, "Distributed Systems", "CS402");

        // Upload notes PDF so real citation is attached to generated AI flashcards
        byte[] notesPdf = buildPdf(List.of("Lamport logical clocks order events using happens-before relations."));
        uploadPdf(student, subjectId, "NOTES", "ds-notes.pdf", notesPdf);

        byte[] sylPdf = buildPdf(List.of("Unit 1: Core Concepts", "Topic One Alpha"));
        UUID sylDocId = uploadPdf(student, subjectId, "SYLLABUS", "ds-syl.pdf", sylPdf);
        when(aiGateway.isAnyModelConfigured()).thenReturn(true);
        when(aiGateway.generate(any(), any(), any(), any(), anyBoolean())).thenReturn(java.util.Optional.empty());

        MvcResult decomp = mockMvc.perform(post("/api/syllabi/decompose")
                        .cookie(student).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CurriculumDtos.DecomposeSyllabusRequest(subjectId, sylDocId))))
                .andExpect(status().isCreated())
                .andReturn();
        String sylId = objectMapper.readTree(decomp.getResponse().getContentAsString()).get("id").asText();

        // Populate 7 approved topics
        var sevenTopics = List.of(
                new CurriculumDtos.EditableTopicDraft("Lamport Clocks", "Unit 1", "Logical time", List.of(), List.of(), 30, 2),
                new CurriculumDtos.EditableTopicDraft("Vector Clocks", "Unit 1", "Causal history", List.of(), List.of(), 30, 2),
                new CurriculumDtos.EditableTopicDraft("Raft Consensus", "Unit 1", "Leader election", List.of(), List.of(), 45, 3),
                new CurriculumDtos.EditableTopicDraft("Paxos Protocol", "Unit 1", "Quorum consensus", List.of(), List.of(), 45, 3),
                new CurriculumDtos.EditableTopicDraft("Two Phase Commit", "Unit 1", "Atomic commit", List.of(), List.of(), 30, 2),
                new CurriculumDtos.EditableTopicDraft("Consistent Hashing", "Unit 1", "Ring partitioning", List.of(), List.of(), 30, 2),
                new CurriculumDtos.EditableTopicDraft("Gossip Protocols", "Unit 1", "Epidemic broadcast", List.of(), List.of(), 30, 2)
        );
        mockMvc.perform(put("/api/syllabi/" + sylId)
                        .cookie(student).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CurriculumDtos.UpdateSyllabusDraftRequest(
                                List.of(new CurriculumDtos.EditableUnitDraft("Unit 1: Distributed", "Core", sevenTopics))
                        ))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/syllabi/" + sylId + "/approve").cookie(student).with(csrf()))
                .andExpect(status().isOk());

        // Mock real AI JSON response returning unique card per call
        final int[] counter = {0};
        when(aiGateway.generateAttempt(any(), eq("FLASHCARD_GENERATE"), any(), any(), eq(true)))
                .thenAnswer(inv -> {
                    int n = ++counter[0];
                    String json = "[{\"frontText\":\"What key property defines concept #" + n + "?\",\"backText\":\"Verified answer from notes for concept #" + n + ".\",\"difficulty\":2}]";
                    return new AiModelGateway.AiAttempt(
                            java.util.Optional.of(new AiModelGateway.AiResponse(json, "GEMINI", "gemini-3.8-flash", false)),
                            null,
                            null
                    );
                });

        // Batch 1 covers 6 topics, leaving 1 uncovered
        MvcResult b1 = mockMvc.perform(post("/api/flashcards/generate-subject/" + subjectId + "/batch")
                        .cookie(student).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.topicsProcessed").value(6))
                .andExpect(jsonPath("$.uncoveredTopicsRemaining").value(1))
                .andExpect(jsonPath("$.aiSource").value("GEMINI"))
                .andReturn();
        JsonNode firstCard = objectMapper.readTree(b1.getResponse().getContentAsString()).get("created").get(0);
        assertThat(firstCard.get("sourceType").asText()).isEqualTo("AI");
        assertThat(firstCard.get("sourceLabel").asText()).contains("ds-notes.pdf p.1");

        // Batch 2 picks up the 7th uncovered topic cleanly!
        mockMvc.perform(post("/api/flashcards/generate-subject/" + subjectId + "/batch")
                        .cookie(student).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.topicsProcessed").value(1))
                .andExpect(jsonPath("$.uncoveredTopicsRemaining").value(0))
                .andExpect(jsonPath("$.skippedExistingTopics").value(6));
    }

    @Test
    void malformedAiResponseAndGeminiErrorsFailHonestlyWithoutInsertingDummyCards() throws Exception {
        Cookie student = registerStudent("fc.errors@example.com", "ErrorUser");
        UUID subjectId = createSubject(student, "Compilers", "CS403");
        byte[] sylPdf = buildPdf(List.of("Unit 1: Parsing", "LL1 Parsing Tables"));
        UUID docId = uploadPdf(student, subjectId, "SYLLABUS", "comp-syl.pdf", sylPdf);

        when(aiGateway.generate(any(), any(), any(), any(), anyBoolean())).thenReturn(java.util.Optional.empty());
        MvcResult decomp = mockMvc.perform(post("/api/syllabi/decompose")
                        .cookie(student).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CurriculumDtos.DecomposeSyllabusRequest(subjectId, docId))))
                .andExpect(status().isCreated())
                .andReturn();
        String sylId = objectMapper.readTree(decomp.getResponse().getContentAsString()).get("id").asText();
        MvcResult approved = mockMvc.perform(post("/api/syllabi/" + sylId + "/approve").cookie(student).with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        String topicId = objectMapper.readTree(approved.getResponse().getContentAsString())
                .get("units").get(0).get("topics").get(0).get("id").asText();

        // Malformed AI JSON
        when(aiGateway.generateAttempt(any(), eq("FLASHCARD_GENERATE"), any(), any(), eq(true)))
                .thenReturn(new AiModelGateway.AiAttempt(
                        java.util.Optional.of(new AiModelGateway.AiResponse("NOT VALID JSON {{{", "GEMINI", "gemini-3.8-flash", false)),
                        null,
                        null
                ));
        mockMvc.perform(post("/api/flashcards/generate/" + topicId + "/meta").cookie(student).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("AI_MALFORMED"));

        // Actual Gemini 429 rate-limit error
        when(aiGateway.generateAttempt(any(), eq("FLASHCARD_GENERATE"), any(), any(), eq(true)))
                .thenReturn(new AiModelGateway.AiAttempt(java.util.Optional.empty(), "AI_RATE_LIMITED", "Rate limited by Gemini API (HTTP 429)."));
        mockMvc.perform(post("/api/flashcards/generate/" + topicId + "/meta").cookie(student).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("AI_RATE_LIMITED"));

        // Verify zero dummy cards were persisted
        mockMvc.perform(get("/api/flashcards?subjectId=" + subjectId).cookie(student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void subjectScopedDueQueueTopicMismatchAndOwnershipIsolationWork() throws Exception {
        Cookie owner = registerStudent("fc.iso.owner@example.com", "Owner");
        Cookie other = registerStudent("fc.iso.other@example.com", "Other");
        UUID subjA = createSubject(owner, "Subject A", "SA1");
        UUID subjB = createSubject(owner, "Subject B", "SB2");

        byte[] sylPdf = buildPdf(List.of("Unit 1: Core", "Topic In A"));
        UUID docA = uploadPdf(owner, subjA, "SYLLABUS", "a.pdf", sylPdf);
        when(aiGateway.generate(any(), any(), any(), any(), anyBoolean())).thenReturn(java.util.Optional.empty());
        MvcResult dA = mockMvc.perform(post("/api/syllabi/decompose")
                        .cookie(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CurriculumDtos.DecomposeSyllabusRequest(subjA, docA))))
                .andExpect(status().isCreated())
                .andReturn();
        String sylA = objectMapper.readTree(dA.getResponse().getContentAsString()).get("id").asText();
        MvcResult appA = mockMvc.perform(post("/api/syllabi/" + sylA + "/approve").cookie(owner).with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        String topicInA = objectMapper.readTree(appA.getResponse().getContentAsString())
                .get("units").get(0).get("topics").get(0).get("id").asText();

        // Topic from Subject A rejected when attached to Subject B
        mockMvc.perform(post("/api/flashcards")
                        .cookie(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subjectId\":\"" + subjB + "\",\"topicId\":\"" + topicInA + "\",\"frontText\":\"Q?\",\"backText\":\"A.\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TOPIC_SUBJECT_MISMATCH"));

        // Valid card in Subject A
        MvcResult cardRes = mockMvc.perform(post("/api/flashcards")
                        .cookie(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subjectId\":\"" + subjA + "\",\"topicId\":\"" + topicInA + "\",\"frontText\":\"What is A?\",\"backText\":\"Definition of A.\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String cardId = objectMapper.readTree(cardRes.getResponse().getContentAsString()).get("id").asText();

        // Due queue scoped by subjectId returns card only for Subject A, empty for Subject B
        mockMvc.perform(get("/api/flashcards/due?subjectId=" + subjA).cookie(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/flashcards/due?subjectId=" + subjB).cookie(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // Cross-user isolation: Other cannot view status, review, edit, or delete Owner's card
        mockMvc.perform(get("/api/flashcards/status?subjectId=" + subjA).cookie(other))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/flashcards/" + cardId + "/review")
                        .cookie(other).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":\"EASY\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/flashcards/" + cardId).cookie(other).with(csrf()))
                .andExpect(status().isForbidden());

        // AGAIN rating sets repetition=0, interval=0, and nextReviewAt ~10m in future
        Instant before = Instant.now();
        mockMvc.perform(post("/api/flashcards/" + cardId + "/review")
                        .cookie(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":\"AGAIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.repetition").value(0))
                .andExpect(jsonPath("$.intervalDays").value(0))
                .andExpect(jsonPath("$.lastRating").value("AGAIN"));

        FlashcardReview persisted = reviewRepository.findByFlashcardId(UUID.fromString(cardId)).orElseThrow();
        assertThat(persisted.getNextReviewAt()).isAfter(before.plusSeconds(500));
        assertThat(flashcardRepository.existsById(UUID.fromString(cardId))).isTrue();
    }

    private UUID createSubject(Cookie cookie, String name, String code) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/subjects")
                        .cookie(cookie).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CurriculumDtos.CreateSubjectRequest(
                                name, code, "lavender", LocalDate.now().plusDays(14)
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID uploadPdf(Cookie cookie, UUID subjectId, String docType, String filename, byte[] bytes) throws Exception {
        MvcResult res = mockMvc.perform(multipart("/api/documents/upload")
                        .file(new MockMultipartFile("file", filename, "application/pdf", bytes))
                        .param("subjectId", subjectId.toString())
                        .param("docType", docType)
                        .cookie(cookie).with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private Cookie registerStudent(String email, String name) throws Exception {
        String ipSuffix = String.valueOf(Math.abs(email.hashCode()) % 240 + 10);
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .with(req -> { req.setRemoteAddr("10.1.0." + ipSuffix); return req; })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"StrongPass123!\",\"displayName\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return res.getResponse().getCookie("SB_SESSION");
    }

    private byte[] buildPdf(List<String> lines) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(50, 720);
                for (String line : lines) {
                    cs.showText(line);
                    cs.newLineAtOffset(0, -18);
                }
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }
}
