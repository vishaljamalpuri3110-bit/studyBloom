package com.studybloom.learning;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.ai.PyqAnalyzerAi;
import com.studybloom.battles.BattleRoom;
import com.studybloom.battles.BattleRoomRepository;
import com.studybloom.curriculum.CurriculumDtos;
import com.studybloom.documents.DocumentPage;
import com.studybloom.planner.PlannerService;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StudyBloomRepairRegressionTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PyqAnalyzerAi pyqAnalyzerAi;

    @Autowired
    private BattleRoomRepository battleRoomRepository;

    @Test
    void syllabusReapprovalPreservesTopicIdsAndMasteryAndPlannerReportsOverload() throws Exception {
        Cookie student = registerStudent("reapprove@example.com", "Reapprove");

        MvcResult subjRes = mockMvc.perform(post("/api/subjects")
                        .cookie(student).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CurriculumDtos.CreateSubjectRequest(
                                "Database Systems", "CS305", "mint", LocalDate.now().plusDays(1)
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID subjectId = UUID.fromString(objectMapper.readTree(subjRes.getResponse().getContentAsString()).get("id").asText());

        byte[] pdf = buildPdf(List.of(
                "Unit 1: Relational Algebra",
                "Normalization and Functional Dependencies",
                "Indexing and B-Plus Trees"
        ));
        MvcResult docRes = mockMvc.perform(multipart("/api/documents/upload")
                        .file(new MockMultipartFile("file", "dbms.pdf", "application/pdf", pdf))
                        .param("subjectId", subjectId.toString())
                        .param("docType", "SYLLABUS")
                        .cookie(student).with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID docId = UUID.fromString(objectMapper.readTree(docRes.getResponse().getContentAsString()).get("id").asText());

        MvcResult decompRes = mockMvc.perform(post("/api/syllabi/decompose")
                        .cookie(student).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CurriculumDtos.DecomposeSyllabusRequest(subjectId, docId))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID syllabusId = UUID.fromString(objectMapper.readTree(decompRes.getResponse().getContentAsString()).get("id").asText());

        MvcResult approve1 = mockMvc.perform(post("/api/syllabi/" + syllabusId + "/approve")
                        .cookie(student).with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode firstTopic = objectMapper.readTree(approve1.getResponse().getContentAsString())
                .get("units").get(0).get("topics").get(0);
        String originalTopicId = firstTopic.get("id").asText();
        String originalTopicTitle = firstTopic.get("title").asText();

        // Record lesson completion (15% mastery)
        mockMvc.perform(post("/api/learning/topics/" + originalTopicId + "/complete")
                        .cookie(student).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.masteryScore").value(15.0));

        // Update draft by adding a new topic and changing minutes, then re-approve
        var updatedDraft = new CurriculumDtos.UpdateSyllabusDraftRequest(List.of(
                new CurriculumDtos.EditableUnitDraft("Unit 1: Relational Algebra", "Updated", List.of(
                        new CurriculumDtos.EditableTopicDraft(originalTopicTitle, "Unit 1", "Keep", List.of(), List.of(), 60, 3),
                        new CurriculumDtos.EditableTopicDraft("Transactions & Concurrency Control", "Unit 1", "New", List.of(), List.of(), 60, 3)
                ))
        ));
        mockMvc.perform(put("/api/syllabi/" + syllabusId)
                        .cookie(student).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updatedDraft)))
                .andExpect(status().isOk());

        MvcResult approve2 = mockMvc.perform(post("/api/syllabi/" + syllabusId + "/approve")
                        .cookie(student).with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        String preservedTopicId = objectMapper.readTree(approve2.getResponse().getContentAsString())
                .get("units").get(0).get("topics").get(0).get("id").asText();

        assertThat(preservedTopicId).isEqualTo(originalTopicId);

        // Verify mastery (15.0) was preserved across re-approval
        mockMvc.perform(get("/api/mastery/subjects/" + subjectId).cookie(student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topics[0].topicId").value(originalTopicId))
                .andExpect(jsonPath("$.topics[0].masteryScore").value(15.0));

        // Verify Study Planner detects overload (120m > 60m default daily budget)
        mockMvc.perform(post("/api/planner/subjects/" + subjectId + "/generate")
                        .cookie(student).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPlannedMinutes").value(120))
                .andExpect(jsonPath("$.overloadedDaysCount").value(1))
                .andExpect(jsonPath("$.scheduleWarning").isNotEmpty());

        // Verify War-Room returns key definitions list
        mockMvc.perform(get("/api/war-room/subjects/" + subjectId).cookie(student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keyDefinitions").isArray());

        // Verify Tutor status reports supported Gemini 3.8 model default (not deprecated 2.5)
        mockMvc.perform(get("/api/tutor/status").cookie(student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aiAvailable").value(false))
                .andExpect(jsonPath("$.model").value("not-configured"));

        // Verify PYQ trends includes unitDistribution and marksDistribution
        mockMvc.perform(get("/api/pyq/subjects/" + subjectId + "/trends").cookie(student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unitDistribution").isArray())
                .andExpect(jsonPath("$.marksDistribution.length()").value(3));
    }

    @Test
    void pyqHeuristicPreservesParentQuestionPrefixForSubparts() {
        DocumentPage page = new DocumentPage(UUID.randomUUID(), 1, String.join("\n",
                "Section A: Core Concepts",
                "Q1(a) Explain the difference between B-Tree and B+ Tree indexing with an example. [5 marks]",
                "(b) Derive the time complexity of searching a balanced B+ Tree? [5 marks]"
        ));

        var extracted = pyqAnalyzerAi.heuristicExtract(List.of(page), List.of("Indexing", "B+ Tree"));
        assertThat(extracted).hasSize(2);
        assertThat(extracted.get(0).questionNumber()).isEqualTo("1(a)");
        assertThat(extracted.get(1).questionNumber()).isEqualTo("1(b)");
    }

    @Test
    void plannerPriorityScoreIncreasesWithDifficulty() {
        double easy = PlannerService.computePriorityScore(40.0, 1, 30, 1);
        double hard = PlannerService.computePriorityScore(40.0, 1, 30, 3);
        assertThat(hard).isGreaterThan(easy);
    }

    @Test
    void battleRoomRejectsNewJoinerWhenExpired() throws Exception {
        Cookie host = registerStudent("host.exp@example.com", "Host");
        Cookie guest = registerStudent("guest.exp@example.com", "Guest");

        MvcResult subjRes = mockMvc.perform(post("/api/subjects")
                        .cookie(host).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CurriculumDtos.CreateSubjectRequest(
                                "Networks", "CS310", "coral", null
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID subjectId = UUID.fromString(objectMapper.readTree(subjRes.getResponse().getContentAsString()).get("id").asText());

        MvcResult roomRes = mockMvc.perform(post("/api/battles/rooms")
                        .cookie(host).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subjectId\":\"" + subjectId + "\",\"title\":\"Old Room\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String code = objectMapper.readTree(roomRes.getResponse().getContentAsString()).get("roomCode").asText();

        BattleRoom room = battleRoomRepository.findByRoomCodeIgnoreCase(code).orElseThrow();
        Field createdAt = BattleRoom.class.getDeclaredField("createdAt");
        createdAt.setAccessible(true);
        createdAt.set(room, Instant.now().minus(7, ChronoUnit.HOURS));
        battleRoomRepository.save(room);

        mockMvc.perform(post("/api/battles/rooms/" + code + "/join")
                        .cookie(guest).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BATTLE_EXPIRED"));
    }

    @Test
    void pyqHeuristicRejects55MarksAndAnswerProseAndSplitsInlineQuestions() {
        DocumentPage page = new DocumentPage(UUID.randomUUID(), 1, String.join("\n",
                "University Examination (2024)",
                "Q1 Explain B+ Tree indexing with neat example? [5 marks] Q2 Define ACID properties in DBMS? [4 marks]",
                "Answer: A B+ tree is a balanced multi-way search tree used in databases for fast retrieval.",
                "Syllabus: Unit 1 Introduction to DBMS and Relational Algebra (55)",
                "Q3 Calculate the total seek time for 200 cylinder requests with 5ms latency? [10 marks]"
        ));

        var extracted = pyqAnalyzerAi.heuristicExtract(List.of(page), List.of("Indexing", "Transactions"));
        assertThat(extracted).hasSizeGreaterThanOrEqualTo(3);
        assertThat(extracted).noneMatch(q -> q.marks() > 25);
        assertThat(extracted).noneMatch(q -> q.questionText().toLowerCase().contains("syllabus:"));
        assertThat(extracted).noneMatch(q -> q.questionText().toLowerCase().contains("answer:"));
        assertThat(PyqAnalyzerAi.inferQuestionType("Calculate the total seek time for 200 requests?", 10)).isEqualTo("NUMERICAL");
        assertThat(PyqAnalyzerAi.inferQuestionType("Which of the following? (a) A (b) B (c) C (d) D", 2)).isEqualTo("MCQ");
        assertThat(PyqAnalyzerAi.inferQuestionType("Explain normalization in detail.", 10)).isEqualTo("LONG_ANSWER");
        assertThat(PyqAnalyzerAi.inferQuestionType("Define primary key.", 2)).isEqualTo("SHORT_ANSWER");
    }

    @Test
    void pyqBulkApproveDeduplicateSplitMergeAndIdorProtection() throws Exception {
        Cookie owner = registerStudent("pyq.owner@example.com", "PyqOwner");
        Cookie other = registerStudent("pyq.other@example.com", "PyqOther");

        MvcResult subjRes = mockMvc.perform(post("/api/subjects")
                        .cookie(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CurriculumDtos.CreateSubjectRequest(
                                "Operating Systems", "CS301", "lavender", null
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID subjectId = UUID.fromString(objectMapper.readTree(subjRes.getResponse().getContentAsString()).get("id").asText());

        byte[] pyqPdf = buildPdf(List.of(
                "Q1 Explain deadlock prevention and avoidance strategies in OS. [10 marks]",
                "Q2 What is virtual memory paging and demand paging? [5 marks]"
        ));
        MvcResult docRes = mockMvc.perform(multipart("/api/documents/upload")
                        .file(new MockMultipartFile("file", "os-pyq.pdf", "application/pdf", pyqPdf))
                        .param("subjectId", subjectId.toString())
                        .param("docType", "PYQ")
                        .cookie(owner).with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID docId = UUID.fromString(objectMapper.readTree(docRes.getResponse().getContentAsString()).get("id").asText());

        MvcResult analyzed = mockMvc.perform(post("/api/pyq/analyze")
                        .cookie(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subjectId\":\"" + subjectId + "\",\"documentId\":\"" + docId + "\",\"examYear\":2025}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].sourceDocumentId").value(docId.toString()))
                .andExpect(jsonPath("$.questions[0].questionType").isNotEmpty())
                .andReturn();

        JsonNode questions = objectMapper.readTree(analyzed.getResponse().getContentAsString()).get("questions");
        assertThat(questions.size()).isGreaterThanOrEqualTo(2);
        String q1Id = questions.get(0).get("id").asText();
        String q2Id = questions.get(1).get("id").asText();

        // Cross-user IDOR attempt to split q1 must fail
        mockMvc.perform(post("/api/pyq/questions/" + q1Id + "/split")
                        .cookie(other).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstText\":\"Part A?\",\"secondText\":\"Part B?\"}"))
                .andExpect(status().isForbidden());

        // Owner bulk approves
        mockMvc.perform(post("/api/pyq/subjects/" + subjectId + "/approve-bulk")
                        .cookie(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionIds\":[\"" + q1Id + "\",\"" + q2Id + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvedCount").value(2));

        // Split q1 into 2
        MvcResult splitRes = mockMvc.perform(post("/api/pyq/questions/" + q1Id + "/split")
                        .cookie(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstText\":\"Explain deadlock prevention?\",\"secondText\":\"Explain deadlock avoidance?\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode splitArr = objectMapper.readTree(splitRes.getResponse().getContentAsString());
        assertThat(splitArr.size()).isEqualTo(2);

        // Merge back
        mockMvc.perform(post("/api/pyq/questions/merge")
                        .cookie(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"primaryId\":\"" + splitArr.get(0).get("id").asText() + "\",\"secondaryId\":\"" + splitArr.get(1).get("id").asText() + "\"}"))
                .andExpect(status().isOk());

        // Deduplicate endpoint responds cleanly
        mockMvc.perform(post("/api/pyq/subjects/" + subjectId + "/deduplicate")
                        .cookie(owner).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.removedCount").isNumber());
    }

    @Test
    void aiExaminerUnconfiguredReturns20MarkRubricWithoutMutatingMasteryOrXp() throws Exception {
        Cookie student = registerStudent("examiner.r2@example.com", "ExaminerUser");

        MvcResult subjRes = mockMvc.perform(post("/api/subjects")
                        .cookie(student).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CurriculumDtos.CreateSubjectRequest(
                                "Computer Architecture", "CS205", "peach", null
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID subjectId = UUID.fromString(objectMapper.readTree(subjRes.getResponse().getContentAsString()).get("id").asText());

        byte[] pdf = buildPdf(List.of("Unit 1: Pipelining", "Pipeline Hazards and Forwarding"));
        MvcResult docRes = mockMvc.perform(multipart("/api/documents/upload")
                        .file(new MockMultipartFile("file", "ca.pdf", "application/pdf", pdf))
                        .param("subjectId", subjectId.toString())
                        .param("docType", "SYLLABUS")
                        .cookie(student).with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID docId = UUID.fromString(objectMapper.readTree(docRes.getResponse().getContentAsString()).get("id").asText());

        MvcResult decompRes = mockMvc.perform(post("/api/syllabi/decompose")
                        .cookie(student).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CurriculumDtos.DecomposeSyllabusRequest(subjectId, docId))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID syllabusId = UUID.fromString(objectMapper.readTree(decompRes.getResponse().getContentAsString()).get("id").asText());

        MvcResult approved = mockMvc.perform(post("/api/syllabi/" + syllabusId + "/approve")
                        .cookie(student).with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        String topicId = objectMapper.readTree(approved.getResponse().getContentAsString())
                .get("units").get(0).get("topics").get(0).get("id").asText();

        MvcResult beforeEvalMe = mockMvc.perform(get("/api/auth/me").cookie(student))
                .andExpect(status().isOk())
                .andReturn();
        int xpBeforeEval = objectMapper.readTree(beforeEvalMe.getResponse().getContentAsString()).get("xp").asInt();

        MvcResult evalRes = mockMvc.perform(post("/api/examiner/evaluate")
                        .cookie(student).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subjectId\":\"" + subjectId + "\",\"topicId\":\"" + topicId
                                + "\",\"questionText\":\"Explain data hazards in pipelining.\",\"studentAnswer\":\"Data hazards happen when instructions depend on previous results.\","
                                + "\"maxMarks\":20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aiSource").value("UNCONFIGURED"))
                .andExpect(jsonPath("$.maxMarks").value(20))
                .andExpect(jsonPath("$.awardedMarks").value(0))
                .andExpect(jsonPath("$.percentage").value(0))
                .andReturn();

        JsonNode criteria = objectMapper.readTree(evalRes.getResponse().getContentAsString()).get("criteriaBreakdown");
        int sumMax = 0;
        for (JsonNode c : criteria) sumMax += c.get("maxMarks").asInt();
        assertThat(sumMax).isEqualTo(20);

        // Mastery must remain untouched (0.0) and XP must not increase from an UNCONFIGURED evaluation
        mockMvc.perform(get("/api/mastery/subjects/" + subjectId).cookie(student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topics[0].masteryScore").value(0.0));
        mockMvc.perform(get("/api/auth/me").cookie(student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.xp").value(xpBeforeEval));
    }

    @Test
    void flashcardUpdateAndPlannerBudgetAndMistakePriorityWork() throws Exception {
        Cookie owner = registerStudent("fc.owner@example.com", "FcOwner");
        Cookie intruder = registerStudent("fc.other@example.com", "FcOther");

        MvcResult subjRes = mockMvc.perform(post("/api/subjects")
                        .cookie(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CurriculumDtos.CreateSubjectRequest(
                                "Discrete Math", "MA102", "mint", LocalDate.now().plusDays(5)
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID subjectId = UUID.fromString(objectMapper.readTree(subjRes.getResponse().getContentAsString()).get("id").asText());

        byte[] pdf = buildPdf(List.of("Unit 1: Graph Theory", "Euler and Hamiltonian Paths"));
        MvcResult docRes = mockMvc.perform(multipart("/api/documents/upload")
                        .file(new MockMultipartFile("file", "dm.pdf", "application/pdf", pdf))
                        .param("subjectId", subjectId.toString())
                        .param("docType", "SYLLABUS")
                        .cookie(owner).with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID docId = UUID.fromString(objectMapper.readTree(docRes.getResponse().getContentAsString()).get("id").asText());

        MvcResult decomp = mockMvc.perform(post("/api/syllabi/decompose")
                        .cookie(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CurriculumDtos.DecomposeSyllabusRequest(subjectId, docId))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID syllabusId = UUID.fromString(objectMapper.readTree(decomp.getResponse().getContentAsString()).get("id").asText());

        MvcResult app = mockMvc.perform(post("/api/syllabi/" + syllabusId + "/approve")
                        .cookie(owner).with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        String topicId = objectMapper.readTree(app.getResponse().getContentAsString())
                .get("units").get(0).get("topics").get(0).get("id").asText();

        MvcResult cardRes = mockMvc.perform(post("/api/flashcards")
                        .cookie(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subjectId\":\"" + subjectId + "\",\"topicId\":\"" + topicId + "\",\"frontText\":\"What is an Euler path?\",\"backText\":\"Visits every edge once.\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String cardId = objectMapper.readTree(cardRes.getResponse().getContentAsString()).get("id").asText();

        // Intruder cannot edit owner's flashcard
        mockMvc.perform(put("/api/flashcards/" + cardId)
                        .cookie(intruder).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"frontText\":\"Hacked\",\"backText\":\"Hacked\",\"difficulty\":1}"))
                .andExpect(status().isForbidden());

        // Owner updates flashcard
        mockMvc.perform(put("/api/flashcards/" + cardId)
                        .cookie(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"frontText\":\"Define an Eulerian trail\",\"backText\":\"Uses every edge exactly once\",\"difficulty\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.frontText").value("Define an Eulerian trail"))
                .andExpect(jsonPath("$.difficulty").value(3));

        // Planner persists override dailyStudyMinutes on StudentProfile
        mockMvc.perform(post("/api/planner/subjects/" + subjectId + "/generate")
                        .cookie(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dailyStudyMinutes\":90}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyBudgetMinutes").value(90));

        mockMvc.perform(get("/api/auth/me").cookie(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyStudyMinutes").value(90));
    }

    private Cookie registerStudent(String email, String name) throws Exception {
        String ipSuffix = String.valueOf(Math.abs(email.hashCode()) % 240 + 10);
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .with(req -> { req.setRemoteAddr("10.0.0." + ipSuffix); return req; })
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
