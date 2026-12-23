package com.studybloom.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class SyllabusDecomposerAi {

    public record TopicDraft(
            String title,
            String moduleName,
            String description,
            List<String> learningObjectives,
            List<String> prerequisiteTitles,
            int estimatedMinutes,
            int difficultyLevel
    ) {}

    public record UnitDraft(
            String title,
            String description,
            List<TopicDraft> topics
    ) {}

    public record SyllabusDraft(
            List<UnitDraft> units,
            String aiSource
    ) {}

    private static final Pattern UNIT_HEADING = Pattern.compile(
            "^(?:unit|module|chapter|section)\\s*(?:[ivxlcdm]+|\\d+)[:.\\-\\s]+(.+)$",
            Pattern.CASE_INSENSITIVE
    );

    private final AiModelGateway aiGateway;
    private final PromptSanitizer sanitizer;
    private final ObjectMapper objectMapper;
    private final Validator validator;

    public SyllabusDecomposerAi(
            AiModelGateway aiGateway,
            PromptSanitizer sanitizer,
            ObjectMapper objectMapper,
            Validator validator
    ) {
        this.aiGateway = aiGateway;
        this.sanitizer = sanitizer;
        this.objectMapper = objectMapper;
        this.validator = validator;
    }

    public SyllabusDraft decompose(UUID userId, String subjectName, String filename, List<String> pageTexts) {
        StringBuilder refBuilder = new StringBuilder();
        int maxPages = Math.min(pageTexts.size(), 12);
        for (int i = 0; i < maxPages; i++) {
            String page = pageTexts.get(i);
            if (page != null && !page.isBlank()) {
                String clipped = page.length() > 2500 ? page.substring(0, 2500) : page;
                refBuilder.append(sanitizer.wrapUntrustedReference(filename, i + 1, clipped)).append("\n");
            }
        }

        String systemPrompt = PromptSanitizer.antiInjectionSystemRule() + "\n\n"
                + """
You are STUDYBLOOM SYLLABUS DECOMPOSER, an academic curriculum extraction engine.

YOUR PRIMARY RESPONSIBILITY:
Convert supplied syllabus documents into an accurate, structured and editable academic curriculum.

STRICT EXTRACTION RULES:
1. Extract only units, chapters, modules and topics supported by the supplied document.
2. Preserve the original syllabus terminology.
3. Preserve the original hierarchy and ordering.
4. Do not invent units, topics, chapters or learning objectives.
5. Do not unnecessarily expand or simplify official topic names.
6. Do not interpret unrelated paragraphs as syllabus topics.
7. Do not create duplicate units or topics.
8. Preserve meaningful subtopic relationships.

SOURCE PAGE REFERENCES:
1. Associate topics with their actual source PDF pages whenever available.
2. Never invent page numbers.
3. If page information is unavailable, return an empty array.
4. Preserve multiple source pages where a topic spans several pages.

STRUCTURAL RULES:
1. Organize content into subjects, units and topics according to the supplied document.
2. Keep topics under their correct parent units.
3. Preserve numbering and sequence.
4. Keep descriptions concise and faithful to the source.
5. Generate learning objectives only when explicitly requested and clearly supported by the source.

STRICT VALIDATION:
1. Every extracted topic must have supporting source evidence.
2. Detect duplicate or repeated topics.
3. Do not silently discard valid topics.
4. Do not truncate the syllabus without explicitly reporting incomplete processing.
5. Never pretend that an incomplete document was fully analyzed.

STRICT OUTPUT FORMAT:
Return ONLY valid JSON matching the exact schema provided by the application.
Do not include Markdown code fences or explanatory text.
Use the correct data types for every field.
Use empty arrays or empty strings when information is unavailable.
Never add fields outside the required schema.

YOUR PRIORITY IS FAITHFUL SYLLABUS EXTRACTION, NOT CREATIVE CURRICULUM GENERATION.

Required JSON schema:
{ "units": [ { "title": "...", "description": "...", "topics": [ { "title": "...", "moduleName": "...", "description": "...", "learningObjectives": ["..."], "prerequisiteTitles": ["..."], "estimatedMinutes": 45, "difficultyLevel": 2 } ] } ] }
Constraints: 1 to 10 units, 1 to 12 topics per unit, estimatedMinutes between 15 and 240, difficultyLevel between 1 and 3. Prerequisite titles must reference exact earlier topic titles.
""";

        String userPrompt = """
Extract and structure the syllabus from the following document content.

Subject:
%s

Document name:
%s

Extracted document text with page references:
%s

Return the curriculum in the required JSON schema.
""".formatted(subjectName, filename, refBuilder);

        Optional<AiModelGateway.AiResponse> aiResp = aiGateway.generate(
                userId, "SYLLABUS_DECOMPOSE", systemPrompt, userPrompt, true
        );

        if (aiResp.isPresent()) {
            try {
                String json = stripCodeFences(aiResp.get().text());
                SyllabusDraft parsed = objectMapper.readValue(json, SyllabusDraft.class);
                SyllabusDraft normalized = validateAndSanitize(parsed, aiResp.get().provider());
                if (!normalized.units().isEmpty()) {
                    return normalized;
                }
            } catch (Exception ignored) {
                // Fall back to deterministic line parser if model JSON failed schema validation
            }
        }

        return heuristicParse(subjectName, pageTexts);
    }

    private SyllabusDraft validateAndSanitize(SyllabusDraft draft, String provider) {
        if (draft == null || draft.units() == null || draft.units().isEmpty()) {
            return new SyllabusDraft(List.of(), provider);
        }
        Set<ConstraintViolation<SyllabusDraft>> violations = validator.validate(draft);
        if (!violations.isEmpty()) {
            return new SyllabusDraft(List.of(), provider);
        }

        List<UnitDraft> cleanUnits = new ArrayList<>();
        for (UnitDraft unit : draft.units()) {
            if (unit == null || unit.title() == null || unit.title().isBlank() || unit.topics() == null) {
                continue;
            }
            List<TopicDraft> cleanTopics = new ArrayList<>();
            for (TopicDraft topic : unit.topics()) {
                if (topic == null || topic.title() == null || topic.title().isBlank()) continue;
                int mins = Math.max(15, Math.min(240, topic.estimatedMinutes() <= 0 ? 35 : topic.estimatedMinutes()));
                int diff = Math.max(1, Math.min(3, topic.difficultyLevel() <= 0 ? 1 : topic.difficultyLevel()));
                cleanTopics.add(new TopicDraft(
                        clip(topic.title().trim(), 190),
                        topic.moduleName() != null ? clip(topic.moduleName().trim(), 150) : unit.title().trim(),
                        topic.description() != null ? clip(topic.description().trim(), 900) : "",
                        topic.learningObjectives() != null ? topic.learningObjectives().stream().limit(6).toList() : List.of(),
                        topic.prerequisiteTitles() != null ? topic.prerequisiteTitles().stream().limit(4).toList() : List.of(),
                        mins,
                        diff
                ));
            }
            if (!cleanTopics.isEmpty()) {
                cleanUnits.add(new UnitDraft(
                        clip(unit.title().trim(), 190),
                        unit.description() != null ? clip(unit.description().trim(), 550) : "",
                        cleanTopics
                ));
            }
        }
        return new SyllabusDraft(cleanUnits, provider);
    }

    /**
     * Clearly labelled non-AI structural extraction when GEMINI_API_KEY is not configured or unreachable.
     */
    private SyllabusDraft heuristicParse(String subjectName, List<String> pageTexts) {
        Map<String, List<TopicDraft>> grouped = new LinkedHashMap<>();
        String currentUnit = "Unit 1: Core Foundations";

        for (String page : pageTexts) {
            if (page == null) continue;
            for (String rawLine : page.split("\\R")) {
                String trimmedRaw = rawLine.trim();
                if (trimmedRaw.isEmpty() || isNoiseLine(trimmedRaw)) continue;
                String line = trimmedRaw.replaceAll("^[•\\-*\\d.)\\s]+", "").trim();
                if (line.length() < 6 || line.length() > 140) continue;
                if (Character.isLowerCase(line.charAt(0)) || line.endsWith("...") || line.endsWith(",")) continue;

                Matcher m = UNIT_HEADING.matcher(trimmedRaw);
                if (m.matches()) {
                    currentUnit = clip(trimmedRaw, 140);
                    grouped.computeIfAbsent(currentUnit, k -> new ArrayList<>());
                } else if (line.split("\\s+").length >= 2 && grouped.getOrDefault(currentUnit, List.of()).size() < 8) {
                    grouped.computeIfAbsent(currentUnit, k -> new ArrayList<>())
                            .add(new TopicDraft(
                                    clip(line, 120),
                                    currentUnit,
                                    "Extracted from uploaded syllabus structure — review and edit before approving.",
                                    List.of("Understand key concepts of " + clip(line, 80)),
                                    List.of(),
                                    35,
                                    1
                            ));
                }
            }
        }

        if (grouped.isEmpty()) {
            grouped.put("Unit 1: " + clip(subjectName, 80), List.of(
                    new TopicDraft(
                            "Course Overview & Key Topics",
                            "Unit 1",
                            "Review and add topics from your syllabus before approving.",
                            List.of("Identify core syllabus units"),
                            List.of(),
                            30,
                            1
                    )
            ));
        }

        List<UnitDraft> units = grouped.entrySet().stream()
                .filter(e -> !e.getValue().isEmpty())
                .limit(10)
                .map(e -> new UnitDraft(e.getKey(), "Extracted from uploaded syllabus", e.getValue()))
                .toList();

        return new SyllabusDraft(units, "HEURISTIC_FALLBACK");
    }

    private static String stripCodeFences(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            trimmed = trimmed.replaceFirst("^```(?:json)?\\s*", "");
            trimmed = trimmed.replaceFirst("\\s*```$", "");
        }
        return trimmed.trim();
    }

    private static boolean isNoiseLine(String line) {
        return line.matches("(?i)^(?:page\\s*\\d+.*|\\d{1,3}|university.*|semester\\s*[-:]?.*|course\\s*(?:code|outcomes?).*|credits?\\s*[:\\-].*|hours?\\s*[:\\-].*|text\\s*books?.*|reference\\s*books?.*)$");
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
