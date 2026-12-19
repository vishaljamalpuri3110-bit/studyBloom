package com.studybloom.curriculum;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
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
class CurriculumAndDocumentIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void studentCanCreateSubjectUploadPdfDecomposeApproveAndIsolateData() throws Exception {
        Cookie studentA = registerStudent("manii.phase3@example.com", "Manii");
        Cookie studentB = registerStudent("vishu.phase3@example.com", "Vishu");

        // 1. Student A creates a subject
        var createSubject = new CurriculumDtos.CreateSubjectRequest(
                "Algorithms & Data Structures",
                "CS301",
                "lavender",
                LocalDate.now().plusDays(14)
        );
        MvcResult subjRes = mockMvc.perform(post("/api/subjects")
                        .cookie(studentA)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createSubject)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Algorithms & Data Structures"))
                .andReturn();

        UUID subjectId = UUID.fromString(objectMapper.readTree(subjRes.getResponse().getContentAsString()).get("id").asText());

        // 2. Student B cannot read Student A's subject
        mockMvc.perform(get("/api/subjects/" + subjectId).cookie(studentB))
                .andExpect(status().isForbidden());

        // 3. Spoofed non-PDF signature is rejected
        MockMultipartFile fakePdf = new MockMultipartFile(
                "file", "malware.pdf", "application/pdf", "not actually a pdf".getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(multipart("/api/documents/upload")
                        .file(fakePdf)
                        .param("subjectId", subjectId.toString())
                        .param("docType", "SYLLABUS")
                        .cookie(studentA)
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_FILE_SIGNATURE"));

        // 4. Real PDF uploaded and extracted with Apache PDFBox
        byte[] pdfBytes = createSampleSyllabusPdf();
        MockMultipartFile realPdf = new MockMultipartFile(
                "file", "cs301_syllabus.pdf", "application/pdf", pdfBytes
        );
        MvcResult uploadRes = mockMvc.perform(multipart("/api/documents/upload")
                        .file(realPdf)
                        .param("subjectId", subjectId.toString())
                        .param("docType", "SYLLABUS")
                        .cookie(studentA)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.pageCount").value(1))
                .andExpect(jsonPath("$.status").value("EXTRACTED"))
                .andReturn();

        UUID docId = UUID.fromString(objectMapper.readTree(uploadRes.getResponse().getContentAsString()).get("id").asText());

        // 5. Student B cannot read Student A's document
        mockMvc.perform(get("/api/documents/" + docId).cookie(studentB))
                .andExpect(status().isForbidden());

        // 6. Decompose syllabus
        MvcResult decompRes = mockMvc.perform(post("/api/syllabi/decompose")
                        .cookie(studentA)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CurriculumDtos.DecomposeSyllabusRequest(subjectId, docId))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn();

        JsonNode decompJson = objectMapper.readTree(decompRes.getResponse().getContentAsString());
        UUID syllabusId = UUID.fromString(decompJson.get("id").asText());
        assertThat(decompJson.get("units").size()).isGreaterThan(0);

        // 7. Student edits draft and approves it
        var editedDraft = new CurriculumDtos.UpdateSyllabusDraftRequest(List.of(
                new CurriculumDtos.EditableUnitDraft(
                        "Unit 1: Recursion & DP",
                        "Core algorithmic techniques",
                        List.of(
                                new CurriculumDtos.EditableTopicDraft(
                                        "Recursion Foundations",
                                        "Unit 1",
                                        "Base cases and recurrence trees",
                                        List.of("Trace recursive calls"),
                                        List.of(),
                                        35,
                                        1
                                ),
                                new CurriculumDtos.EditableTopicDraft(
                                        "Dynamic Programming",
                                        "Unit 1",
                                        "Memoization and tabulation",
                                        List.of("Identify overlapping subproblems"),
                                        List.of("Recursion Foundations"),
                                        50,
                                        2
                                )
                        )
                )
        ));

        mockMvc.perform(put("/api/syllabi/" + syllabusId)
                        .cookie(studentA)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(editedDraft)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/syllabi/" + syllabusId + "/approve")
                        .cookie(studentA)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.units[0].topics.length()").value(2))
                .andExpect(jsonPath("$.units[0].topics[1].prerequisiteTopicIds.length()").value(1));

        // 8. Dashboard summary reflects persisted subject & topics
        mockMvc.perform(get("/api/dashboard").cookie(studentA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subjects[0].name").value("Algorithms & Data Structures"))
                .andExpect(jsonPath("$.subjects[0].totalTopics").value(2))
                .andExpect(jsonPath("$.upcomingExams[0].daysRemaining").value(14));
    }

    private Cookie registerStudent(String email, String name) throws Exception {
        var req = MapRequest.register(email, name);
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return res.getResponse().getCookie("SB_SESSION");
    }

    private byte[] createSampleSyllabusPdf() throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(50, 720);
                cs.showText("Unit 1: Asymptotic Analysis and Recursion");
                cs.newLineAtOffset(0, -18);
                cs.showText("- Recurrence Relations and Master Theorem");
                cs.newLineAtOffset(0, -18);
                cs.showText("- Dynamic Programming and Memoization");
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private static final class MapRequest {
        static com.studybloom.identity.AuthDtos.RegisterRequest register(String email, String name) {
            return new com.studybloom.identity.AuthDtos.RegisterRequest(email, "StrongPass123!", name);
        }
    }
}
