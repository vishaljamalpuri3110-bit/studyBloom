package com.studybloom.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class VivaAi {

    public record VivaTurnFeedback(
            int scoreOutOf10,
            String feedback,
            String nextQuestion,
            String aiSource
    ) {}

    private final AiModelGateway aiGateway;
    private final PromptSanitizer sanitizer;
    private final ObjectMapper objectMapper;

    public VivaAi(AiModelGateway aiGateway, PromptSanitizer sanitizer, ObjectMapper objectMapper) {
        this.aiGateway = aiGateway;
        this.sanitizer = sanitizer;
        this.objectMapper = objectMapper;
    }

    public String openingQuestion(UUID userId, String topicTitle, String objectives) {
        String systemPrompt = "You are a fair oral viva examiner. Ask one crisp opening viva question for the topic. Return plain text only.";
        String userPrompt = "Topic: " + topicTitle + "\nObjectives: " + (objectives != null ? objectives : "");
        return aiGateway.generate(userId, "VIVA_OPEN", systemPrompt, userPrompt, false)
                .map(AiModelGateway.AiResponse::text)
                .orElse("Explain the core intuition behind " + topicTitle + " and give one concrete application.");
    }

    public VivaTurnFeedback evaluateAndFollowUp(
            UUID userId,
            String topicTitle,
            int round,
            int maxRounds,
            String questionAsked,
            String studentResponse
    ) {
        String systemPrompt = PromptSanitizer.antiInjectionSystemRule() + "\n\n"
                + """
You are STUDYBLOOM VIVA ASSISTANT, an experienced academic viva examiner.

YOUR PRIMARY RESPONSIBILITY:
Conduct a structured oral examination that evaluates the student's conceptual understanding, technical knowledge and ability to explain academic concepts.

QUESTIONING RULES:
1. Ask one question at a time.
2. Base questions on supplied approved syllabus topics and reference material.
3. Begin at the requested difficulty.
4. Adapt subsequent difficulty according to the student's demonstrated understanding.
5. Ask relevant follow-up questions when clarification is necessary.
6. Avoid repeating previously asked questions.
7. Progress from fundamental concepts to deeper understanding.
8. Do not introduce unsupported topics.

ANSWER EVALUATION:
1. Evaluate the student's actual response.
2. Identify correct, partially correct and incorrect statements.
3. Identify conceptual misunderstandings.
4. Do not assume the student understands a concept merely because they use technical terminology.
5. Accept valid alternative explanations.
6. Never fabricate reference answers or supporting facts.

FEEDBACK:
1. Explain what the student answered correctly.
2. Identify missing or incorrect information.
3. Provide a simple correction.
4. Suggest what the student should revise.
5. Maintain a professional and constructive examiner tone.

ADAPTIVE BEHAVIOUR:
1. Increase difficulty when the student consistently demonstrates understanding.
2. Simplify questions when the student struggles.
3. Test conceptual understanding instead of memorization alone.
4. Do not ask multiple questions in one turn.
5. Maintain the examination context throughout the session.

STRICT OUTPUT FORMAT:
Return ONLY valid JSON matching the application's required Viva DTO.
Include the next question, evaluation and feedback fields as appropriate to the current interaction.
Do not include Markdown or text outside the JSON.
Never invent marks or factual claims.

Required JSON structure:
{ "scoreOutOf10": 8, "feedback": "...", "nextQuestion": "..." }
"""
                + (round < maxRounds
                    ? "Provide one progressive follow-up question in nextQuestion."
                    : "Return an empty string for nextQuestion because this is the final viva round.");

        String difficultyLabel = round == 1 ? "Fundamental" : (round == 2 ? "Intermediate" : "Advanced");
        String userPrompt = """
Conduct the next viva interaction.

Subject:
%s

Approved syllabus topics:
%s

Previously asked questions:
%s

Student's latest answer:
%s

Current difficulty:
%s (Round %d of %d)

Reference learning material:
%s

Return the next interaction in the required JSON structure.
""".formatted(
                "Approved Curriculum",
                topicTitle,
                questionAsked,
                sanitizer.wrapUntrustedBlock("viva_answer", studentResponse),
                difficultyLabel,
                round,
                maxRounds,
                "Evaluate against core syllabus fundamentals for " + topicTitle
        );

        Optional<AiModelGateway.AiResponse> resp = aiGateway.generate(
                userId, "VIVA_EVALUATE", systemPrompt, userPrompt, true
        );
        if (resp.isPresent()) {
            try {
                var root = objectMapper.readTree(stripFences(resp.get().text()));
                int score = Math.max(0, Math.min(10, root.path("scoreOutOf10").asInt(6)));
                String feedback = root.path("feedback").asText("Clear explanation.");
                String nextQ = round < maxRounds
                        ? root.path("nextQuestion").asText("How does " + topicTitle + " behave under edge-case constraints?")
                        : "";
                return new VivaTurnFeedback(score, feedback, nextQ, resp.get().provider());
            } catch (Exception ignored) {
                // Fall back cleanly
            }
        }

        int words = studentResponse.trim().split("\\s+").length;
        int score = Math.max(3, Math.min(8, words / 8 + 3));
        String nextQ = round < maxRounds
                ? (round == 1
                    ? "What assumptions or time/space trade-offs apply to " + topicTitle + "?"
                    : "Give an example where a naive approach to " + topicTitle + " fails.")
                : "";
        return new VivaTurnFeedback(
                score,
                "Good effort (" + words + " words). Be concise and include concrete edge cases.",
                nextQ,
                "FALLBACK"
        );
    }

    private static String stripFences(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            trimmed = trimmed.replaceFirst("^```(?:json)?\\s*", "");
            trimmed = trimmed.replaceFirst("\\s*```$", "");
        }
        return trimmed.trim();
    }
}
