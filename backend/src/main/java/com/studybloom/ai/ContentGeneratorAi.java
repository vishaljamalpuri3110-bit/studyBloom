package com.studybloom.ai;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class ContentGeneratorAi {

    public record LessonDraft(
            String conceptExplanation,
            List<String> steps,
            List<String> examples,
            String mermaidSyntax,
            List<String> resources,
            String aiSource
    ) {}

    public record GeneratedFlashcard(String frontText, String backText, int difficulty) {
        public GeneratedFlashcard(String frontText, String backText) {
            this(frontText, backText, 2);
        }
    }

    public record GeneratedQuestion(
            String type,
            int difficulty,
            String prompt,
            List<String> options,
            String correctAnswer,
            String explanation
    ) {}

    public record StructuredNotesDraft(
            String title,
            String summary,
            String structuredMarkdown,
            List<GeneratedFlashcard> flashcards,
            String aiSource
    ) {}

    private final AiModelGateway aiGateway;
    private final DiagramGeneratorAi diagramGeneratorAi;
    private final PromptSanitizer sanitizer;
    private final ObjectMapper objectMapper;

    public ContentGeneratorAi(
            AiModelGateway aiGateway,
            DiagramGeneratorAi diagramGeneratorAi,
            PromptSanitizer sanitizer,
            ObjectMapper objectMapper
    ) {
        this.aiGateway = aiGateway;
        this.diagramGeneratorAi = diagramGeneratorAi;
        this.sanitizer = sanitizer;
        this.objectMapper = objectMapper;
    }

    public LessonDraft generateLesson(
            UUID userId,
            String subjectName,
            String topicTitle,
            String objectives,
            String groundedContext
    ) {
        String systemPrompt = PromptSanitizer.antiInjectionSystemRule() + "\n\n"
                + "You are an encouraging university study tutor. Generate structured study material in JSON:\n"
                + "{ \"conceptExplanation\": \"...\", \"steps\": [\"...\"], \"examples\": [\"...\"], "
                + "\"mermaidSyntax\": \"flowchart TD\\n ...\", \"resources\": [\"...\"] }\n"
                + "Keep explanations clear, well-spaced, accurate, and grounded in the syllabus objectives and provided reference text.";

        String userPrompt = "Subject: " + subjectName + "\nTopic: " + topicTitle
                + "\nLearning objectives: " + (objectives != null ? objectives : "Master core concepts")
                + (groundedContext != null && !groundedContext.isBlank()
                    ? "\n\nGrounded material:\n" + sanitizer.wrapUntrustedBlock("student_notes", groundedContext)
                    : "");

        Optional<AiModelGateway.AiResponse> resp = aiGateway.generate(
                userId, "LESSON_GENERATE", systemPrompt, userPrompt, true
        );

        if (resp.isPresent()) {
            try {
                var root = objectMapper.readTree(stripFences(resp.get().text()));
                String concept = root.path("conceptExplanation").asText("");
                List<String> steps = readStringList(root.path("steps"));
                List<String> examples = readStringList(root.path("examples"));
                String mermaid = root.path("mermaidSyntax").asText("");
                List<String> resources = readStringList(root.path("resources"));
                if (!diagramGeneratorAi.isSafeAndValidMermaid(mermaid)) {
                    mermaid = diagramGeneratorAi.generate(userId, topicTitle, "flowchart", "").mermaidSyntax();
                }
                if (!concept.isBlank() && !steps.isEmpty()) {
                    return new LessonDraft(concept, steps, examples, mermaid, resources, resp.get().provider());
                }
            } catch (Exception ignored) {
                // Fall back cleanly below
            }
        }

        String safeMermaid = "flowchart TD\n"
                + "    A[\"" + topicTitle.replace("\"", "'") + "\"] --> B[\"Core Principle\"]\n"
                + "    B --> C[\"Step-by-Step Procedure\"]\n"
                + "    C --> D[\"Practice & Verify\"]";

        return new LessonDraft(
                topicTitle + " is a core topic in " + subjectName + ". Configure GEMINI_API_KEY on the backend to synthesize a complete AI explanation grounded in your uploaded lecture PDFs.",
                List.of(
                        "Review syllabus objectives: " + (objectives != null && !objectives.isBlank() ? objectives : topicTitle),
                        "Connect inputs, rules or formulas, and edge cases from your uploaded notes.",
                        "Solve practice questions to test active recall."
                ),
                List.of(
                        "Trace a small concrete input for " + topicTitle + " step by step before timed quizzes."
                ),
                safeMermaid,
                List.of(
                        "Upload lecture notes for " + topicTitle + " in Syllabus & PDFs",
                        "Practice mini-quiz questions after reading"
                ),
                "UNCONFIGURED"
        );
    }

    public record FlashcardGenerationResult(
            List<GeneratedFlashcard> cards,
            String aiSource,
            String errorCode,
            String message
    ) {
        public boolean isTemplateFallback() {
            return "TEMPLATE".equals(aiSource);
        }

        public boolean isHardFailure() {
            return "AI_ERROR".equals(aiSource) || "AI_MALFORMED".equals(aiSource);
        }
    }

    public boolean isAnyModelConfigured() {
        return aiGateway.isAnyModelConfigured();
    }

    public List<GeneratedFlashcard> generateFlashcards(UUID userId, String topicTitle, String referenceText) {
        return generateFlashcardsWithMeta(userId, "Approved Curriculum", topicTitle, referenceText).cards();
    }

    public FlashcardGenerationResult generateFlashcardsWithMeta(
            UUID userId,
            String subjectName,
            String topicTitle,
            String referenceText
    ) {
        String safeSubject = (subjectName == null || subjectName.isBlank()) ? "Approved Curriculum" : subjectName.trim();
        String systemPrompt = PromptSanitizer.antiInjectionSystemRule() + "\n\n"
                + """
You are STUDYBLOOM FLASHCARD GENERATOR, an academic active-recall learning engine.

YOUR PRIMARY RESPONSIBILITY:
Create accurate, useful flashcards that help students understand and remember approved syllabus concepts.

CONTENT RULES:
1. Generate flashcards only from supplied study material and approved syllabus topics.
2. Cover important definitions, concepts, terminology, processes, comparisons and applications.
3. Each flashcard must test one clear learning objective.
4. Keep questions specific and unambiguous.
5. Keep answers concise but sufficiently informative.
6. Use simple student-friendly language.
7. Include explanations where necessary.
8. Avoid duplicate and repetitive flashcards.
9. Prioritize conceptual understanding over rote memorization.
10. Do not introduce unsupported facts.

QUESTION QUALITY:
1. Questions must require meaningful recall.
2. Avoid vague questions such as "Explain everything about this topic."
3. Use comparison questions when two concepts are commonly confused.
4. Use process questions when understanding sequence matters.
5. Use application questions when the material supports practical examples.
6. Do not make answers unnecessarily long.

SOURCE ACCURACY:
1. Every factual answer must be supported by supplied content.
2. Never fabricate citations or source pages.
3. Preserve important academic terminology.
4. If information is insufficient, do not generate a flashcard from it.

STRICT OUTPUT FORMAT:
Return ONLY valid JSON matching the application's required flashcard DTO.
Do not include Markdown or additional explanations.
Use only permitted fields and correct data types.
Never invent missing source references.

Generate educational flashcards, not random trivia.

Required JSON array structure:
[ { "frontText": "Clear specific question?", "backText": "Concise accurate answer", "difficulty": 2 } ]
difficulty must be 1 (Easy), 2 (Medium), or 3 (Hard).
""";

        String learningMaterial = sanitizer.wrapUntrustedBlock("topic_reference", referenceText);
        String userPrompt = """
Generate flashcards for the following approved topic.

Subject:
%s

Topic:
%s

Learning material:
%s

Requested flashcard count:
%s

Return only the required JSON structure.
""".formatted(safeSubject, topicTitle, learningMaterial, "4 to 6");

        AiModelGateway.AiAttempt attempt = aiGateway.generateAttempt(
                userId, "FLASHCARD_GENERATE", systemPrompt, userPrompt, true
        );
        if (attempt.isSuccess()) {
            try {
                List<GeneratedFlashcard> cards = objectMapper.readValue(
                        stripFences(attempt.response().get().text()), new TypeReference<>() {}
                );
                Set<String> seenFronts = new LinkedHashSet<>();
                List<GeneratedFlashcard> clean = new ArrayList<>();
                for (GeneratedFlashcard c : cards) {
                    if (c == null || c.frontText() == null || c.backText() == null) continue;
                    String f = c.frontText().trim();
                    String b = c.backText().trim();
                    if (f.length() < 8 || b.length() < 8) continue;
                    if (!seenFronts.add(f.toLowerCase(Locale.ROOT))) continue;
                    clean.add(new GeneratedFlashcard(f, b, Math.max(1, Math.min(3, c.difficulty() <= 0 ? 2 : c.difficulty()))));
                    if (clean.size() >= 8) break;
                }
                if (!clean.isEmpty()) {
                    return new FlashcardGenerationResult(clean, attempt.response().get().provider(), null, null);
                }
                return new FlashcardGenerationResult(
                        List.of(),
                        "AI_MALFORMED",
                        "AI_MALFORMED",
                        "The AI model returned an empty or unusable flashcard list for \"" + topicTitle + "\". Please retry."
                );
            } catch (Exception ex) {
                return new FlashcardGenerationResult(
                        List.of(),
                        "AI_MALFORMED",
                        "AI_MALFORMED",
                        "The AI model returned malformed JSON while generating flashcards for \"" + topicTitle + "\". Please retry."
                );
            }
        }

        // If Gemini/Ollama IS configured but returned an actual API error, surface it honestly
        if (!"AI_UNCONFIGURED".equals(attempt.failureCode())) {
            String detail = attempt.failureDetail() != null && !attempt.failureDetail().isBlank()
                    ? attempt.failureDetail()
                    : "AI flashcard generation failed. Please retry.";
            return new FlashcardGenerationResult(List.of(), "AI_ERROR", attempt.failureCode(), detail);
        }

        // When no AI credentials are configured, return clearly labelled starter templates (never masqueraded as AI)
        List<GeneratedFlashcard> templates = List.of(
                new GeneratedFlashcard(
                        "What core problem does " + topicTitle + " solve, and when should you apply it?",
                        "State the main goal, inputs/preconditions, and expected outcome for " + topicTitle + ".",
                        1
                ),
                new GeneratedFlashcard(
                        "What key steps or mechanisms make " + topicTitle + " work?",
                        "Outline the core rule, invariant, or formula driving " + topicTitle + " and check base cases.",
                        2
                ),
                new GeneratedFlashcard(
                        "What common exam pitfall or edge case happens in " + topicTitle + "?",
                        "Verify boundary inputs, assumptions, and prerequisite rules before finalizing an answer on " + topicTitle + ".",
                        3
                )
        );
        return new FlashcardGenerationResult(
                templates,
                "TEMPLATE",
                "AI_UNCONFIGURED",
                "GEMINI_API_KEY is not configured on the backend — starter study templates were created instead of AI-generated note cards."
        );
    }

    public List<GeneratedQuestion> generateQuestions(UUID userId, String topicTitle, int difficulty, String context) {
        int clampedDiff = Math.max(1, Math.min(3, difficulty));
        String systemPrompt = PromptSanitizer.antiInjectionSystemRule() + "\n\n"
                + "Generate 4 multiple-choice exam questions for the topic as a JSON array:\n"
                + "[ { \"type\": \"MCQ\", \"difficulty\": " + clampedDiff + ", \"prompt\": \"...\", "
                + "\"options\": [\"A\", \"B\", \"C\", \"D\"], \"correctAnswer\": \"A\", \"explanation\": \"...\" } ]\n"
                + "Ensure correctAnswer exactly matches one element of options.";

        String userPrompt = "Topic: " + topicTitle + "\nDifficulty (1-3): " + clampedDiff
                + (context != null && !context.isBlank()
                    ? "\nReference:\n" + sanitizer.wrapUntrustedBlock("topic_notes", context)
                    : "");

        Optional<AiModelGateway.AiResponse> resp = aiGateway.generate(
                userId, "QUESTION_GENERATE", systemPrompt, userPrompt, true
        );
        if (resp.isPresent()) {
            try {
                List<GeneratedQuestion> list = objectMapper.readValue(
                        stripFences(resp.get().text()), new TypeReference<>() {}
                );
                List<GeneratedQuestion> valid = list.stream()
                        .filter(q -> q.prompt() != null && !q.prompt().isBlank()
                                && q.options() != null && q.options().size() >= 2
                                && q.correctAnswer() != null && q.options().contains(q.correctAnswer()))
                        .map(q -> new GeneratedQuestion(
                                "MCQ",
                                Math.max(1, Math.min(3, q.difficulty() <= 0 ? clampedDiff : q.difficulty())),
                                q.prompt().trim(),
                                q.options(),
                                q.correctAnswer(),
                                q.explanation() != null ? q.explanation() : ""
                        ))
                        .limit(6)
                        .toList();
                if (!valid.isEmpty()) return valid;
            } catch (Exception ignored) {
                // Fall back cleanly
            }
        }

        return List.of(
                new GeneratedQuestion(
                        "MCQ",
                        clampedDiff,
                        "Which study strategy best reinforces mastery of " + topicTitle + "?",
                        List.of(
                                "Active recall with worked examples and boundary-case testing",
                                "Passive re-reading without testing understanding",
                                "Skipping prerequisite concepts completely",
                                "Memorizing final answers without tracing steps"
                        ),
                        "Active recall with worked examples and boundary-case testing",
                        "Testing yourself on mechanisms and boundary cases strengthens retrieval and identifies gaps."
                ),
                new GeneratedQuestion(
                        "MCQ",
                        clampedDiff,
                        "When checking a solution involving " + topicTitle + ", what should you verify first?",
                        List.of(
                                "Boundary conditions, constraints, and prerequisite invariants",
                                "Only formatting and font size",
                                "Skipping intermediate derivations",
                                "Ignoring problem constraints"
                        ),
                        "Boundary conditions, constraints, and prerequisite invariants",
                        "Most exam errors in " + topicTitle + " occur when boundary conditions or assumptions are overlooked."
                )
        );
    }

    public String generateRevisionSheet(
            UUID userId,
            String subjectName,
            List<String> weakTopicDetails,
            List<String> pyqThemes,
            List<String> lessonSnippets,
            List<String> mistakeInsights
    ) {
        if (weakTopicDetails.isEmpty() && pyqThemes.isEmpty() && lessonSnippets.isEmpty() && mistakeInsights.isEmpty()) {
            return "";
        }

        String systemPrompt = "Create a high-impact one-page Markdown exam revision sheet grounded ONLY in the student's actual weak topics, saved lesson concepts, recent mistakes, and historical PYQ themes. "
                + "Include concrete concepts/formulas/checks and quick self-test bullets. Never fabricate exam predictions or generic filler.";
        String userPrompt = "Subject: " + subjectName
                + "\nRed-zone weak topics:\n" + String.join("\n", weakTopicDetails)
                + "\nSaved topic concepts & notes:\n" + String.join("\n", lessonSnippets)
                + "\nRecent mistakes & missing points:\n" + String.join("\n", mistakeInsights)
                + "\nHistorical PYQ themes:\n" + String.join("\n", pyqThemes);

        Optional<AiModelGateway.AiResponse> resp = aiGateway.generate(
                userId, "REVISION_SHEET", systemPrompt, userPrompt, false
        );
        if (resp.isPresent()) {
            return resp.get().text();
        }

        StringBuilder md = new StringBuilder();
        md.append("## ").append(subjectName).append(" — Priority Revision Sheet\n\n");
        if (!weakTopicDetails.isEmpty()) {
            md.append("### Red-Zone Weak Topics\n");
            for (String w : weakTopicDetails) {
                md.append("- ").append(w).append("\n");
            }
            md.append("\n");
        }
        if (!lessonSnippets.isEmpty()) {
            md.append("### Key Concepts From Your Study Materials\n");
            for (String s : lessonSnippets) {
                md.append("- ").append(s).append("\n");
            }
            md.append("\n");
        }
        if (!mistakeInsights.isEmpty()) {
            md.append("### Recent Mistakes to Fix\n");
            for (String m : mistakeInsights) {
                md.append("- ").append(m).append("\n");
            }
            md.append("\n");
        }
        if (!pyqThemes.isEmpty()) {
            md.append("### Recurring Historical PYQ Topics\n");
            for (String p : pyqThemes) {
                md.append("- ").append(p).append("\n");
            }
            md.append("\n");
        }
        md.append("*Historical frequency and mastery signals help focus revision and do not guarantee future exam questions.*");
        return md.toString();
    }

    public StructuredNotesDraft structureTranscriptOrOcr(UUID userId, String sourceType, String sourceRef, String rawText) {
        String systemPrompt = PromptSanitizer.antiInjectionSystemRule() + "\n\n"
                + "Turn the extracted " + sourceType + " text into clean study notes as JSON:\n"
                + "{ \"title\": \"...\", \"summary\": \"...\", \"structuredMarkdown\": \"...\", "
                + "\"flashcards\": [ { \"frontText\": \"...\", \"backText\": \"...\", \"difficulty\": 2 } ] }";

        String clipped = rawText.length() > 7000 ? rawText.substring(0, 7000) : rawText;
        String userPrompt = "Source: " + sourceRef + "\n\nExtracted text:\n"
                + sanitizer.wrapUntrustedBlock(sourceType, clipped);

        Optional<AiModelGateway.AiResponse> resp = aiGateway.generate(
                userId, "NOTES_STRUCTURE", systemPrompt, userPrompt, true
        );
        if (resp.isPresent()) {
            try {
                var root = objectMapper.readTree(stripFences(resp.get().text()));
                String title = root.path("title").asText(sourceType + " Study Notes");
                String summary = root.path("summary").asText("");
                String md = root.path("structuredMarkdown").asText("");
                List<GeneratedFlashcard> cards = new ArrayList<>();
                if (root.path("flashcards").isArray()) {
                    for (var c : root.path("flashcards")) {
                        String f = c.path("frontText").asText("");
                        String b = c.path("backText").asText("");
                        int diff = c.path("difficulty").asInt(2);
                        if (!f.isBlank() && !b.isBlank()) cards.add(new GeneratedFlashcard(f, b, diff));
                    }
                }
                if (!md.isBlank()) {
                    return new StructuredNotesDraft(title, summary, md, cards, resp.get().provider());
                }
            } catch (Exception ignored) {
                // Fall back cleanly
            }
        }

        String preview = clipped.length() > 1200 ? clipped.substring(0, 1200) + "..." : clipped;
        return new StructuredNotesDraft(
                sourceType + " Notes",
                "Structured from " + sourceRef,
                "### Key Extracted Content\n\n" + preview,
                List.of(new GeneratedFlashcard("Key takeaway from " + sourceRef, preview.substring(0, Math.min(220, preview.length())), 2)),
                "UNCONFIGURED"
        );
    }

    private List<String> readStringList(com.fasterxml.jackson.databind.JsonNode node) {
        List<String> list = new ArrayList<>();
        if (node.isArray()) {
            node.forEach(item -> {
                String txt = item.asText("").trim();
                if (!txt.isBlank()) list.add(txt);
            });
        }
        return list;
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
