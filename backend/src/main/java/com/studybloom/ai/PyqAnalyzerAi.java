package com.studybloom.ai;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.documents.DocumentPage;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class PyqAnalyzerAi {

    public record ExtractedPyq(
            String questionNumber,
            String sectionLabel,
            String questionText,
            String matchedTopicTitle,
            int pageNumber,
            int marks,
            int difficulty,
            String confidence
    ) {}

    public record PyqAnalysisResult(List<ExtractedPyq> questions, String aiSource) {}

    public record PracticeQuestion(
            String format,
            String topicTitle,
            int marks,
            int difficulty,
            String prompt,
            List<String> options,
            String answerKey,
            String explanation
    ) {}

    private static final Pattern QUESTION_START = Pattern.compile(
            "^(?:Q(?:uestion)?\\.?\\s*(\\d+(?:\\s*\\([a-z0-9]+\\))?)|(\\d+(?:\\.[a-z0-9]+)?|\\d+\\s*\\([a-z0-9]+\\))[.)]|\\(([a-z]|[ivx]+)\\))\\s+(.+)$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern SECTION_HEADING = Pattern.compile(
            "^(?:section|part|unit|module)\\s*[-–:]?\\s*([A-Z0-9IVX]+(?:\\s*[:\\-]\\s*.*)?)$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern MARKS_PATTERN = Pattern.compile(
            "(?:\\[|\\()\\s*(\\d{1,2})(?:\\s*\\+\\s*(\\d{1,2}))?\\s*(?:marks?|m)\\s*(?:\\]|\\))\\s*$|\\[\\s*(\\d{1,2})(?:\\s*\\+\\s*(\\d{1,2}))?\\s*\\]\\s*$|\\b(\\d{1,2})\\s*marks?\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern INLINE_QUESTION_SPLIT = Pattern.compile(
            "(?<=\\?|\\])\\s+(?=(?:Q(?:uestion)?\\.?\\s*\\d+|\\d+\\s*\\([a-z0-9]+\\))[.):\\s])",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern QUESTION_CUE_VERBS = Pattern.compile(
            "\\b(explain|define|derive|compare|contrast|differentiate|distinguish|what|why|how|which|when|where|who|list|enumerate|state|prove|show that|find|calculate|compute|solve|evaluate|discuss|design|implement|write|sketch|draw|illustrate|justify|analyze|analyse|outline|describe|determine)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern BOILERPLATE_HEADER = Pattern.compile(
            "(?i)^(?:roll\\s*no\\.?|seat\\s*no\\.?|prn|max\\.?\\s*marks|total\\s*marks|time\\s*[:\\-]|duration|instructions\\s*to\\s*candidates|attempt\\s*any|all\\s*questions\\s*are\\s*compulsory|p\\.t\\.o\\.?|end\\s*of\\s*(?:question\\s*)?paper|university|semester|examination|printed\\s*pages|course\\s*code|answer\\s*key|solution\\s*[:\\-]|ans\\.?\\s*[:\\-]|marking\\s*scheme|course\\s*outcome|co\\d+\\s*[:\\-]|syllabus\\s*[:\\-]|reference\\s*books?|text\\s*books?).*"
    );
    private static final Pattern NOISE_STOP_LINE = Pattern.compile(
            "(?i)^(?:answer|ans|solution|explanation|rubric|marking\\s*scheme|syllabus|learning\\s*objectives?|course\\s*outcomes?|note)\\s*[:\\-].*"
    );

    private final AiModelGateway aiGateway;
    private final PromptSanitizer sanitizer;
    private final ObjectMapper objectMapper;

    public PyqAnalyzerAi(AiModelGateway aiGateway, PromptSanitizer sanitizer, ObjectMapper objectMapper) {
        this.aiGateway = aiGateway;
        this.sanitizer = sanitizer;
        this.objectMapper = objectMapper;
    }

    public PyqAnalysisResult extractAndClassify(
            UUID userId,
            String filename,
            List<DocumentPage> pages,
            List<String> syllabusTopicTitles
    ) {
        StringBuilder refs = new StringBuilder();
        int limit = Math.min(pages.size(), 12);
        for (int i = 0; i < limit; i++) {
            DocumentPage p = pages.get(i);
            String cleaned = cleanExamPage(p.getExtractedText());
            if (!cleaned.isBlank()) {
                String clipped = cleaned.length() > 3000 ? cleaned.substring(0, 3000) : cleaned;
                refs.append(sanitizer.wrapUntrustedReference(filename, p.getPageNumber(), clipped)).append("\n");
            }
        }

        String systemPrompt = PromptSanitizer.antiInjectionSystemRule() + "\n\n"
                + """
You are STUDYBLOOM PYQ ANALYZER, an academic examination-paper extraction and analysis engine.

YOUR PRIMARY RESPONSIBILITY:
Analyze supplied previous-year examination papers and extract accurate, evidence-supported examination information.

STRICT EXTRACTION RULES:
1. Extract only questions explicitly present in the supplied examination text.
2. Preserve the original wording of every question.
3. Preserve question numbers, marks, examination years and page references whenever available.
4. Never rewrite an extracted historical question as a generated question.
5. Never invent missing examination details.
6. If text is incomplete or unreadable, identify the uncertainty.
7. Never combine separate questions into one question.

SYLLABUS MAPPING:
1. Map extracted questions to the supplied approved syllabus topics.
2. Use the closest genuinely relevant topic.
3. Do not invent syllabus topics.
4. If mapping cannot be established, return an empty topic field.
5. Do not force every question into a syllabus category.

FREQUENCY AND TREND ANALYSIS:
1. Calculate frequency only from the supplied extracted question records.
2. Count actual occurrences.
3. Do not treat similar questions as identical without a defensible matching basis.
4. Distinguish repeated questions from conceptually similar questions.
5. Calculate marks distribution only when marks are available.
6. Never fabricate years, frequency counts, percentages or trends.
7. Never claim a topic is likely to appear in a future examination.

GENERATED PRACTICE QUESTIONS:
If practice questions are requested, generate them separately.
Clearly identify them as AI-generated practice questions.
Never include them in historical PYQ statistics.

STRICT OUTPUT RULES:
Return ONLY valid JSON matching the exact structure supplied by the application.
Do not include Markdown, explanations or additional text outside the JSON.
Use empty strings or empty arrays when information is unavailable.
Never invent missing information.

ACCURACY IS MORE IMPORTANT THAN THE NUMBER OF QUESTIONS EXTRACTED.

Required JSON array structure:
[ { "questionNumber": "Q1", "sectionLabel": "Section A", "questionText": "...", "matchedTopicTitle": "...", "pageNumber": 1, "marks": 5, "difficulty": 2, "confidence": "HIGH" } ]
""";

        String approvedTopics = syllabusTopicTitles.isEmpty() ? "NONE" : String.join(" | ", syllabusTopicTitles);
        String userPrompt = """
Analyze the following examination paper.

Examination document:
%s

Approved syllabus topics:
%s

Return the extracted questions, topic mapping and analysis using the required JSON structure.
""".formatted(refs, approvedTopics);

        Optional<AiModelGateway.AiResponse> resp = aiGateway.generate(
                userId, "PYQ_ANALYZE", systemPrompt, userPrompt, true
        );
        if (resp.isPresent()) {
            try {
                List<ExtractedPyq> parsed = objectMapper.readValue(
                        stripFences(resp.get().text()), new TypeReference<>() {}
                );
                Set<String> seenNorm = new LinkedHashSet<>();
                List<ExtractedPyq> clean = new ArrayList<>();
                for (ExtractedPyq q : parsed) {
                    if (q == null || q.questionText() == null) continue;
                    String text = cleanQuestionText(q.questionText());
                    if (!isValidCompleteQuestion(text)) continue;
                    String key = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
                    if (!seenNorm.add(key)) continue;

                    int safeMarks = Math.max(1, Math.min(100, q.marks() <= 0 ? 5 : q.marks()));
                    boolean suspicious = safeMarks > 25 || text.length() > 450;
                    String topic = q.matchedTopicTitle() != null ? q.matchedTopicTitle().trim() : "";
                    String conf = suspicious ? "LOW" : normalizeConfidence(q.confidence(), topic);
                    clean.add(new ExtractedPyq(
                            q.questionNumber() != null ? clip(q.questionNumber().trim(), 30) : "",
                            q.sectionLabel() != null ? clip(q.sectionLabel().trim(), 110) : "",
                            text,
                            topic,
                            Math.max(1, q.pageNumber()),
                            safeMarks,
                            Math.max(1, Math.min(3, q.difficulty() <= 0 ? (safeMarks >= 8 ? 3 : (safeMarks >= 4 ? 2 : 1)) : q.difficulty())),
                            conf
                    ));
                    if (clean.size() >= 45) break;
                }
                if (!clean.isEmpty()) {
                    return new PyqAnalysisResult(clean, resp.get().provider());
                }
            } catch (Exception ignored) {
                // Fall back to structured multi-line parser
            }
        }

        return new PyqAnalysisResult(heuristicExtract(pages, syllabusTopicTitles), "HEURISTIC_FALLBACK");
    }

    public List<ExtractedPyq> heuristicExtract(List<DocumentPage> pages, List<String> topicTitles) {
        List<ExtractedPyq> found = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        String currentSection = "";
        String currentParentNum = "";

        for (DocumentPage page : pages) {
            String cleaned = cleanExamPage(page.getExtractedText());
            if (cleaned.isBlank()) continue;

            // Pre-split lines that accidentally contain two inline questions jammed together
            List<String> normalizedLines = new ArrayList<>();
            for (String r : cleaned.split("\\R")) {
                String t = r.replaceAll("\\s+", " ").trim();
                if (t.isEmpty()) continue;
                for (String piece : INLINE_QUESTION_SPLIT.split(t)) {
                    String p = piece.trim();
                    if (!p.isEmpty()) normalizedLines.add(p);
                }
            }

            String currentNum = "";
            StringBuilder currentBuf = new StringBuilder();

            for (String line : normalizedLines) {
                if (BOILERPLATE_HEADER.matcher(line).matches() || NOISE_STOP_LINE.matcher(line).matches()) {
                    flushQuestion(found, seen, currentNum, currentSection, currentBuf, page.getPageNumber(), topicTitles);
                    currentNum = "";
                    continue;
                }

                Matcher secM = SECTION_HEADING.matcher(line);
                if (secM.matches() && line.length() < 80) {
                    flushQuestion(found, seen, currentNum, currentSection, currentBuf, page.getPageNumber(), topicTitles);
                    currentNum = "";
                    currentParentNum = "";
                    currentSection = line;
                    continue;
                }

                Matcher qM = QUESTION_START.matcher(line);
                if (qM.matches()) {
                    flushQuestion(found, seen, currentNum, currentSection, currentBuf, page.getPageNumber(), topicTitles);
                    String rawToken = extractNumberToken(qM);
                    // Preserve parent question number for standalone subparts like (b), (ii)
                    if (qM.group(3) != null && !currentParentNum.isBlank()) {
                        currentNum = clip(currentParentNum + "(" + rawToken + ")", 28);
                    } else {
                        currentNum = rawToken;
                        String base = rawToken.replaceAll("\\(.*$", "").trim();
                        if (!base.isBlank() && base.matches(".*\\d+.*")) {
                            currentParentNum = base;
                        }
                    }
                    String body = qM.group(4) != null ? qM.group(4).trim() : line;
                    currentBuf.append(body);
                    // Flush immediately if single-line question already carries ending marks or ?
                    if (body.endsWith("?") || MARKS_PATTERN.matcher(body).find()) {
                        flushQuestion(found, seen, currentNum, currentSection, currentBuf, page.getPageNumber(), topicTitles);
                        currentNum = "";
                    }
                    if (found.size() >= 35) return found;
                } else if (currentBuf.length() > 0) {
                    // Prevent runaway concatenation of syllabus/answer prose onto a question
                    if (currentBuf.length() + line.length() > 520) {
                        flushQuestion(found, seen, currentNum, currentSection, currentBuf, page.getPageNumber(), topicTitles);
                        currentNum = "";
                        continue;
                    }
                    currentBuf.append(' ').append(line);
                    if (line.endsWith("?") || MARKS_PATTERN.matcher(line).find()) {
                        flushQuestion(found, seen, currentNum, currentSection, currentBuf, page.getPageNumber(), topicTitles);
                        currentNum = "";
                        if (found.size() >= 35) return found;
                    }
                } else if (line.endsWith("?") && isValidCompleteQuestion(line)) {
                    // Unnumbered standalone direct question
                    currentBuf.append(line);
                    flushQuestion(found, seen, "", currentSection, currentBuf, page.getPageNumber(), topicTitles);
                    if (found.size() >= 35) return found;
                }
            }
            flushQuestion(found, seen, currentNum, currentSection, currentBuf, page.getPageNumber(), topicTitles);
            if (found.size() >= 35) break;
        }
        return found;
    }

    private void flushQuestion(
            List<ExtractedPyq> out,
            Set<String> seen,
            String questionNumber,
            String sectionLabel,
            StringBuilder buf,
            int pageNumber,
            List<String> topicTitles
    ) {
        if (buf.length() == 0) return;
        String raw = buf.toString().trim();
        buf.setLength(0);

        int marks = extractMarks(raw);
        String stripped = cleanQuestionText(MARKS_PATTERN.matcher(raw).replaceAll("").trim());
        if (!isValidCompleteQuestion(stripped)) {
            return;
        }
        String normKey = stripped.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        if (!seen.add(normKey)) {
            return;
        }

        TopicMatch match = bestMatchingTopic(stripped, topicTitles);
        boolean suspicious = marks > 25 || stripped.length() > 450;
        String confidence = suspicious ? "LOW" : ((match.score >= 2) ? "HIGH" : (match.score == 1 ? "MEDIUM" : "LOW"));
        int difficulty = marks >= 8 ? 3 : (marks >= 4 ? 2 : 1);

        out.add(new ExtractedPyq(
                questionNumber,
                sectionLabel,
                stripped,
                match.title,
                pageNumber,
                Math.min(25, Math.max(1, marks)),
                difficulty,
                confidence
        ));
    }

    public static String inferQuestionType(String text, int marks) {
        if (text == null) return "DESCRIPTIVE";
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.matches(".*\\(a\\).*\\(b\\).*\\(c\\).*") || lower.contains("choose the correct") || lower.contains("multiple choice")) {
            return "MCQ";
        }
        if (lower.matches(".*\\b(calculate|compute|solve|find the value|evaluate the integral|numerical)\\b.*")
                && lower.matches(".*\\d+.*")) {
            return "NUMERICAL";
        }
        if (marks <= 3) return "SHORT_ANSWER";
        if (marks >= 8) return "LONG_ANSWER";
        return "DESCRIPTIVE";
    }

    private static String extractNumberToken(Matcher qM) {
        for (int g = 1; g <= 3; g++) {
            String val = qM.group(g);
            if (val != null && !val.isBlank()) {
                return clip(val.trim(), 24);
            }
        }
        return "";
    }

    private static int extractMarks(String text) {
        Matcher m = MARKS_PATTERN.matcher(text);
        while (m.find()) {
            try {
                int candidate = -1;
                if (m.group(1) != null) {
                    int a = Integer.parseInt(m.group(1));
                    int b = m.group(2) != null ? Integer.parseInt(m.group(2)) : 0;
                    candidate = a + b;
                } else if (m.group(3) != null) {
                    int a = Integer.parseInt(m.group(3));
                    int b = m.group(4) != null ? Integer.parseInt(m.group(4)) : 0;
                    candidate = a + b;
                } else if (m.group(5) != null) {
                    candidate = Integer.parseInt(m.group(5));
                }
                // Ignore implausible exam-question marks (e.g., years or page/total-paper sums like 55/100)
                if (candidate >= 1 && candidate <= 25) {
                    return candidate;
                }
            } catch (NumberFormatException ignored) {
                return 5;
            }
        }
        return 5;
    }

    public static boolean isValidCompleteQuestion(String text) {
        if (text == null) return false;
        String t = text.trim();
        if (t.length() < 22 || t.split("\\s+").length < 4) return false;
        if (BOILERPLATE_HEADER.matcher(t).matches()) return false;
        if (t.endsWith("...") || t.endsWith("…")) return false;

        char first = t.charAt(0);
        // Reject fragments beginning mid-sentence with lowercase unless prefixed by numbering or subpart
        if (Character.isLowerCase(first)) return false;

        boolean hasQuestionMark = t.contains("?");
        boolean hasCue = QUESTION_CUE_VERBS.matcher(t).find();
        return hasQuestionMark || hasCue;
    }

    private static String cleanExamPage(String raw) {
        if (raw == null) return "";
        String[] lines = raw.replace("\r\n", "\n").split("\\R");
        StringBuilder sb = new StringBuilder();
        for (String l : lines) {
            String trimmed = l.replaceAll("[ \\t]+", " ").trim();
            if (trimmed.isEmpty()) continue;
            if (trimmed.matches("(?i)^(?:page\\s*\\d+(?:\\s*(?:of|/)\\s*\\d+)?|\\d{1,3}|[-_=]{3,})$")) continue;
            sb.append(trimmed).append('\n');
        }
        return sb.toString();
    }

    private static String cleanQuestionText(String text) {
        return text.replaceAll("\\s+", " ")
                .replaceAll("^[,;:\\-]+\\s*", "")
                .trim();
    }

    private static String normalizeConfidence(String conf, String topicTitle) {
        if (topicTitle == null || topicTitle.isBlank()) return "LOW";
        if (conf == null) return "MEDIUM";
        String up = conf.trim().toUpperCase(Locale.ROOT);
        if (up.equals("HIGH") || up.equals("MEDIUM") || up.equals("LOW")) return up;
        return "MEDIUM";
    }

    private record TopicMatch(String title, int score) {}

    private TopicMatch bestMatchingTopic(String question, List<String> topicTitles) {
        String lowerQ = question.toLowerCase(Locale.ROOT);
        String best = "";
        int bestHits = 0;
        for (String title : topicTitles) {
            int hits = 0;
            for (String word : title.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
                if (word.length() > 3 && lowerQ.contains(word)) hits++;
            }
            if (hits > bestHits) {
                bestHits = hits;
                best = title;
            }
        }
        return new TopicMatch(best, bestHits);
    }

    private static String stripFences(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            trimmed = trimmed.replaceFirst("^```(?:json)?\\s*", "");
            trimmed = trimmed.replaceFirst("\\s*```$", "");
        }
        return trimmed.trim();
    }

    public List<PracticeQuestion> generatePracticeQuestions(
            UUID userId,
            String subjectName,
            String topicTitle,
            String format,
            int marks,
            int difficulty
    ) {
        String normFormat = (format == null || format.isBlank()) ? "SHORT_ANSWER" : format.trim().toUpperCase(Locale.ROOT);
        int safeMarks = Math.max(1, Math.min(25, marks <= 0 ? (normFormat.equals("LONG_ANSWER") ? 10 : (normFormat.equals("MCQ") ? 2 : 5)) : marks));
        int safeDiff = Math.max(1, Math.min(3, difficulty <= 0 ? 2 : difficulty));

        String systemPrompt = PromptSanitizer.antiInjectionSystemRule() + "\n\n"
                + "You are a university examination paper setter. Generate 3 distinct, exam-standard "
                + normFormat + " questions worth " + safeMarks + " marks each (difficulty " + safeDiff + "/3) "
                + "for the topic. Avoid repetitive or superficial wording. Return ONLY a JSON array:\n"
                + "[ { \"format\": \"" + normFormat + "\", \"topicTitle\": \"" + topicTitle.replace("\"", "'") + "\", "
                + "\"marks\": " + safeMarks + ", \"difficulty\": " + safeDiff + ", \"prompt\": \"...\", "
                + "\"options\": [\"...\"], \"answerKey\": \"...\", \"explanation\": \"...\" } ]\n"
                + "For MCQ include exactly 4 options and ensure answerKey matches one option. For non-MCQ formats leave options as [].";

        String userPrompt = "Subject: " + subjectName + "\nApproved Syllabus Topic: " + topicTitle
                + "\nFormat: " + normFormat + "\nMarks per question: " + safeMarks;

        Optional<AiModelGateway.AiResponse> resp = aiGateway.generate(
                userId, "PYQ_PRACTICE_GEN", systemPrompt, userPrompt, true
        );
        if (resp.isPresent()) {
            try {
                List<PracticeQuestion> list = objectMapper.readValue(
                        stripFences(resp.get().text()), new TypeReference<>() {}
                );
                List<PracticeQuestion> clean = list.stream()
                        .filter(q -> q != null && q.prompt() != null && q.prompt().trim().length() >= 15)
                        .map(q -> new PracticeQuestion(
                                normFormat,
                                topicTitle,
                                safeMarks,
                                safeDiff,
                                q.prompt().trim(),
                                q.options() != null ? q.options() : List.of(),
                                q.answerKey() != null ? q.answerKey().trim() : "",
                                q.explanation() != null ? q.explanation().trim() : ""
                        ))
                        .limit(5)
                        .toList();
                if (!clean.isEmpty()) return clean;
            } catch (Exception ignored) {
                // Fall back to honest structured prompt notice below
            }
        }

        // Clearly labeled non-AI structural exam prompt when Gemini is unconfigured
        return List.of(
                new PracticeQuestion(
                        normFormat,
                        topicTitle,
                        safeMarks,
                        safeDiff,
                        "[" + safeMarks + " marks · " + normFormat.replace('_', ' ') + "] Explain the core mechanism, constraints, and one practical example of " + topicTitle + ".",
                        normFormat.equals("MCQ")
                                ? List.of(
                                        "Apply the formal definition, check constraints, and trace a worked example",
                                        "Skip boundary checks and memorize final output",
                                        "List the heading without explaining steps",
                                        "Assume prerequisites always hold without verifying"
                                )
                                : List.of(),
                        normFormat.equals("MCQ")
                                ? "Apply the formal definition, check constraints, and trace a worked example"
                                : "Outline: (1) Definition, (2) Step-by-step working, (3) Concrete example, (4) Edge cases.",
                        "Configure GEMINI_API_KEY on the backend to generate tailored university-level questions and detailed model answers."
                )
        );
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
