package com.studybloom.learning;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.coder.CodeExecutionProvider;
import com.studybloom.coder.CoderArenaController;
import com.studybloom.coder.CoderArenaService;
import com.studybloom.curriculum.CurriculumDtos;
import com.studybloom.tutor.TutorController;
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
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EndToEndLearningPlatformIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private CodeExecutionProvider executionProvider;

    @Test
    void fullStudentLearningWorkflowEnforcesOwnershipAndDeterministicScoring() throws Exception {
        Cookie studentA = registerStudent("anni.full@example.com", "Anni");
        Cookie studentB = registerStudent("vishu.full@example.com", "Vishu");

        // 1. Create subject due tomorrow (triggers <24h War-Room)
        MvcResult subjRes = mockMvc.perform(post("/api/subjects")
                        .cookie(studentA)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CurriculumDtos.CreateSubjectRequest(
                                "Dynamic Algorithms", "CS401", "lavender", LocalDate.now().plusDays(1)
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID subjectId = UUID.fromString(objectMapper.readTree(subjRes.getResponse().getContentAsString()).get("id").asText());

        // 2. Upload notes PDF & decompose syllabus
        byte[] notesPdf = buildPdf(List.of(
                "Unit 1: Dynamic Programming",
                "Memoization caches overlapping subproblem results in top-down recursion.",
                "What is optimal substructure in dynamic programming?"
        ));
        MockMultipartFile pdfFile = new MockMultipartFile("file", "dp_notes.pdf", "application/pdf", notesPdf);
        MvcResult docRes = mockMvc.perform(multipart("/api/documents/upload")
                        .file(pdfFile)
                        .param("subjectId", subjectId.toString())
                        .param("docType", "SYLLABUS")
                        .cookie(studentA)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID docId = UUID.fromString(objectMapper.readTree(docRes.getResponse().getContentAsString()).get("id").asText());

        MvcResult decompRes = mockMvc.perform(post("/api/syllabi/decompose")
                        .cookie(studentA)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CurriculumDtos.DecomposeSyllabusRequest(subjectId, docId))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID syllabusId = UUID.fromString(objectMapper.readTree(decompRes.getResponse().getContentAsString()).get("id").asText());

        MvcResult approveRes = mockMvc.perform(post("/api/syllabi/" + syllabusId + "/approve")
                        .cookie(studentA)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        UUID topicId = UUID.fromString(objectMapper.readTree(approveRes.getResponse().getContentAsString())
                .get("units").get(0).get("topics").get(0).get("id").asText());

        // 3. Learning Studio lesson + completion
        mockMvc.perform(get("/api/learning/topics/" + topicId).cookie(studentA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topicId").value(topicId.toString()));

        mockMvc.perform(post("/api/learning/topics/" + topicId + "/complete")
                        .cookie(studentA)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true))
                .andExpect(jsonPath("$.masteryScore").value(15.0));

        // 4. Flashcards + SM-2 review
        MvcResult cardRes = mockMvc.perform(post("/api/flashcards")
                        .cookie(studentA)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LearningAndFlashcardController.CreateFlashcardRequest(
                                        subjectId, topicId, "What is memoization?", "Top-down caching of subproblems"))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID cardId = UUID.fromString(objectMapper.readTree(cardRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/flashcards/" + cardId + "/review")
                        .cookie(studentA)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LearningAndFlashcardController.ReviewFlashcardRequest("GOOD"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.repetition").value(1))
                .andExpect(jsonPath("$.intervalDays").value(1));

        // 5. RAG Tutor cites Student A's own document and NEVER leaks to Student B
        MvcResult convRes = mockMvc.perform(post("/api/tutor/conversations")
                        .cookie(studentA)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new TutorController.CreateConversationRequest(subjectId, topicId, "EXPLAIN", "DP Chat"))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID convId = UUID.fromString(objectMapper.readTree(convRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/tutor/conversations/" + convId + "/messages")
                        .cookie(studentA)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new TutorController.SendMessageRequest("Explain memoization in dynamic programming", "EXPLAIN", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.citations[0].filename").value("dp_notes.pdf"))
                .andExpect(jsonPath("$.citations[0].pageNumber").value(1))
                .andExpect(jsonPath("$.aiSource").value("UNAVAILABLE"));

        mockMvc.perform(get("/api/tutor/conversations/" + convId + "/messages").cookie(studentB))
                .andExpect(status().isForbidden());

        // 6. PYQ Analysis & War-Room
        mockMvc.perform(post("/api/pyq/analyze")
                        .cookie(studentA)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subjectId\":\"" + subjectId + "\",\"documentId\":\"" + docId + "\",\"examYear\":2025}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPapers").value(1));

        mockMvc.perform(get("/api/war-room/subjects/" + subjectId).cookie(studentA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.examWithin24Hours").value(true));

        // 7. Coder Arena with mocked JDoodle provider
        when(executionProvider.isConfigured()).thenReturn(true);
        when(executionProvider.supportedLanguages()).thenReturn(List.of(
                new CodeExecutionProvider.RuntimeLanguage("java", "Java 21", "java", "5", "java")
        ));
        when(executionProvider.execute(any()))
                .thenReturn(new CodeExecutionProvider.ExecutionResult(true, false, false, "SUCCESS", "15\n", "", "0.02", "18000"))
                .thenReturn(new CodeExecutionProvider.ExecutionResult(true, false, false, "SUCCESS", "20\n", "", "0.02", "18000"))
                .thenReturn(new CodeExecutionProvider.ExecutionResult(true, false, false, "SUCCESS", "42\n", "", "0.02", "18000"));

        MvcResult chRes = mockMvc.perform(get("/api/coder-arena/challenges?subjectId=" + subjectId + "&topicId=" + topicId)
                        .cookie(studentA))
                .andExpect(status().isOk())
                .andReturn();
        UUID challengeId = UUID.fromString(objectMapper.readTree(chRes.getResponse().getContentAsString()).get(0).get("id").asText());

        mockMvc.perform(post("/api/coder-arena/submit")
                        .cookie(studentA)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CoderArenaController.SubmitCodeRequest(
                                challengeId, "java", "public class Main { public static void main(String[] a){} }", "", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.passedCount").value(3));

        // 8. Peer Battle room lifecycle + server-authoritative 10x10 scoring
        MvcResult roomRes = mockMvc.perform(post("/api/battles/rooms")
                        .cookie(studentA)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subjectId\":\"" + subjectId + "\",\"title\":\"CS401 Sprint\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalQuestions").value(10))
                .andExpect(jsonPath("$.marksPerQuestion").value(10))
                .andExpect(jsonPath("$.maxTotalScore").value(100))
                .andReturn();
        String roomCode = objectMapper.readTree(roomRes.getResponse().getContentAsString()).get("roomCode").asText();

        mockMvc.perform(post("/api/battles/rooms/" + roomCode + "/join")
                        .cookie(studentB)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leaderboard.length()").value(2));

        MvcResult startRes = mockMvc.perform(post("/api/battles/rooms/" + roomCode + "/advance")
                        .cookie(studentA)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.activeQuestion.questionNumber").value(1))
                .andExpect(jsonPath("$.activeQuestion.marks").value(10))
                .andReturn();

        String firstOption = objectMapper.readTree(startRes.getResponse().getContentAsString())
                .get("activeQuestion").get("options").get(0).asText();
        mockMvc.perform(post("/api/battles/rooms/" + roomCode + "/answer")
                        .cookie(studentB)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionIdx\":0,\"selectedOption\":" + objectMapper.writeValueAsString(firstOption) + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewerAnsweredCurrent").value(true));

        // 9. Flashcards auto-generation & deduplication
        MvcResult autoGen1 = mockMvc.perform(post("/api/flashcards/generate/" + topicId)
                        .cookie(studentA)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        assertThat(objectMapper.readTree(autoGen1.getResponse().getContentAsString()).size()).isGreaterThan(0);

        MvcResult autoGen2 = mockMvc.perform(post("/api/flashcards/generate/" + topicId)
                        .cookie(studentA)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        assertThat(objectMapper.readTree(autoGen2.getResponse().getContentAsString()).size()).isEqualTo(0);

        // Gamification summary reflects earned XP and badges
        MvcResult gamRes = mockMvc.perform(get("/api/gamification/summary").cookie(studentA))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode gamJson = objectMapper.readTree(gamRes.getResponse().getContentAsString());
        assertThat(gamJson.get("xp").asInt()).isGreaterThan(0);
    }

    private Cookie registerStudent(String email, String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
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
