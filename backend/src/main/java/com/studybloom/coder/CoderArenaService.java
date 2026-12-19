package com.studybloom.coder;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.common.AppProperties;
import com.studybloom.common.OwnershipGuard;
import com.studybloom.common.RateLimiterService;
import com.studybloom.common.StudyBloomException;
import com.studybloom.curriculum.Subject;
import com.studybloom.curriculum.SubjectRepository;
import com.studybloom.curriculum.Topic;
import com.studybloom.curriculum.TopicRepository;
import com.studybloom.gamification.GamificationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class CoderArenaService {

    public record TestCaseSpec(String stdin, String expectedOutput, boolean hidden) {}

    public record ChallengePublicDto(
            UUID id,
            UUID subjectId,
            UUID topicId,
            String title,
            String prompt,
            String languageDefault,
            Map<String, String> starterCode,
            List<TestCaseSpec> sampleTestCases,
            int hiddenTestCount,
            int difficulty
    ) {}

    public record TestCaseOutcomeDto(
            int caseIndex,
            boolean hidden,
            boolean passed,
            String expectedOutput,
            String actualOutput
    ) {}

    public record SubmissionResponseDto(
            UUID submissionId,
            UUID challengeId,
            String language,
            String status,
            int passedCount,
            int totalCount,
            String stdout,
            String stderr,
            String cpuTimeSec,
            String memoryKb,
            int remainingDailyQuota,
            List<TestCaseOutcomeDto> testOutcomes,
            Instant createdAt
    ) {}

    private final CodingChallengeRepository challengeRepository;
    private final CodingSubmissionRepository submissionRepository;
    private final SubjectRepository subjectRepository;
    private final TopicRepository topicRepository;
    private final CodeExecutionProvider executionProvider;
    private final RateLimiterService rateLimiter;
    private final AppProperties appProperties;
    private final GamificationService gamificationService;
    private final OwnershipGuard ownershipGuard;
    private final ObjectMapper objectMapper;

    public CoderArenaService(
            CodingChallengeRepository challengeRepository,
            CodingSubmissionRepository submissionRepository,
            SubjectRepository subjectRepository,
            TopicRepository topicRepository,
            CodeExecutionProvider executionProvider,
            RateLimiterService rateLimiter,
            AppProperties appProperties,
            GamificationService gamificationService,
            OwnershipGuard ownershipGuard,
            ObjectMapper objectMapper
    ) {
        this.challengeRepository = challengeRepository;
        this.submissionRepository = submissionRepository;
        this.subjectRepository = subjectRepository;
        this.topicRepository = topicRepository;
        this.executionProvider = executionProvider;
        this.rateLimiter = rateLimiter;
        this.appProperties = appProperties;
        this.gamificationService = gamificationService;
        this.ownershipGuard = ownershipGuard;
        this.objectMapper = objectMapper;
    }

    public List<CodeExecutionProvider.RuntimeLanguage> listRuntimes() {
        return executionProvider.supportedLanguages();
    }

    public boolean isExecutionConfigured() {
        return executionProvider.isConfigured();
    }

    public int remainingQuota(UUID userId) {
        int dailyQuota = appProperties.jdoodle() != null && appProperties.jdoodle().dailyQuotaPerStudent() > 0
                ? appProperties.jdoodle().dailyQuotaPerStudent()
                : 30;
        Instant startOfDay = LocalDate.now(ZoneOffset.UTC).atStartOfDay().toInstant(ZoneOffset.UTC);
        long used = submissionRepository.countByUserIdAndCreatedAtAfter(userId, startOfDay);
        return Math.max(0, dailyQuota - (int) used);
    }

    @Transactional
    public List<ChallengePublicDto> listOrBootstrapChallenges(UUID userId, UUID subjectId, UUID topicId) {
        Subject subject = subjectRepository.findById(subjectId)
                .orElseThrow(() -> StudyBloomException.notFound("Subject not found."));
        ownershipGuard.verifyOwner(subject.getUserId(), userId, "subject");

        List<CodingChallenge> existing = topicId != null
                ? challengeRepository.findByUserIdAndTopicIdOrderByCreatedAtDesc(userId, topicId)
                : challengeRepository.findByUserIdAndSubjectIdOrderByCreatedAtDesc(userId, subjectId);

        if (existing.isEmpty()) {
            Topic topic = topicId != null ? topicRepository.findById(topicId).orElse(null) : null;
            String topicTitle = topic != null ? topic.getTitle() : subject.getName();
            existing = List.of(createDefaultChallenge(userId, subject.getId(), topicId, topicTitle));
        }

        return existing.stream().map(this::toPublicChallenge).toList();
    }

    @Transactional
    public ChallengePublicDto createChallenge(
            UUID userId, UUID subjectId, UUID topicId, String title, String prompt,
            Map<String, String> starterCode, List<TestCaseSpec> testCases, int difficulty
    ) {
        Subject subject = subjectRepository.findById(subjectId)
                .orElseThrow(() -> StudyBloomException.notFound("Subject not found."));
        ownershipGuard.verifyOwner(subject.getUserId(), userId, "subject");
        if (testCases == null || testCases.isEmpty()) {
            throw StudyBloomException.badRequest("NO_TEST_CASES", "Provide at least one backend test case.");
        }

        CodingChallenge saved = challengeRepository.save(new CodingChallenge(
                userId,
                subjectId,
                topicId,
                title.trim(),
                prompt.trim(),
                "java",
                writeJson(starterCode != null ? starterCode : defaultStarterMap()),
                writeJson(testCases),
                Math.max(1, Math.min(3, difficulty))
        ));
        return toPublicChallenge(saved);
    }

    @Transactional
    public SubmissionResponseDto submitSolution(
            UUID userId, UUID challengeId, String language, String sourceCode, String customStdin, boolean runOnly
    ) {
        rateLimiter.checkLimit("coder:submit:" + userId, 12, Duration.ofMinutes(5));
        if (remainingQuota(userId) <= 0) {
            throw StudyBloomException.rateLimited("Daily remote code execution quota reached. Try again tomorrow.");
        }

        CodingChallenge challenge = challengeRepository.findById(challengeId)
                .orElseThrow(() -> StudyBloomException.notFound("Coding challenge not found."));
        ownershipGuard.verifyOwner(challenge.getUserId(), userId, "coding challenge");

        if (!executionProvider.isConfigured()) {
            return new SubmissionResponseDto(
                    UUID.randomUUID(),
                    challenge.getId(),
                    language,
                    "UNCONFIGURED",
                    0,
                    0,
                    "",
                    "Remote execution requires JDOODLE_CLIENT_ID and JDOODLE_CLIENT_SECRET configured on the backend.",
                    null,
                    null,
                    remainingQuota(userId),
                    List.of(),
                    Instant.now()
            );
        }

        if (runOnly) {
            CodeExecutionProvider.ExecutionResult res = executionProvider.execute(
                    new CodeExecutionProvider.ExecutionRequest(language, sourceCode, customStdin)
            );
            String status = res.creditExhausted() ? "QUOTA_EXHAUSTED"
                    : (res.timedOut() ? "TIMEOUT" : (res.executed() ? res.statusMessage() : res.statusMessage()));
            CodingSubmission sub = submissionRepository.save(new CodingSubmission(
                    challenge.getId(), userId, language, sourceCode, status, 0, 0,
                    res.output(), res.errorOutput(), res.cpuTimeSec(), res.memoryKb(), "[]"
            ));
            return toSubmissionDto(sub, List.of(), remainingQuota(userId));
        }

        List<TestCaseSpec> cases = readTestCases(challenge.getTestCasesJson());
        List<TestCaseOutcomeDto> outcomes = new ArrayList<>(cases.size());
        int passed = 0;
        String lastStdout = "";
        String lastStderr = "";
        String lastCpu = null;
        String lastMem = null;
        String finalStatus = "ACCEPTED";

        for (int i = 0; i < cases.size(); i++) {
            TestCaseSpec tc = cases.get(i);
            CodeExecutionProvider.ExecutionResult res = executionProvider.execute(
                    new CodeExecutionProvider.ExecutionRequest(language, sourceCode, tc.stdin())
            );
            lastStdout = res.output();
            lastStderr = res.errorOutput();
            lastCpu = res.cpuTimeSec();
            lastMem = res.memoryKb();

            if (!res.executed()) {
                finalStatus = res.statusMessage();
                outcomes.add(new TestCaseOutcomeDto(
                        i + 1, tc.hidden(), false,
                        tc.hidden() ? "[Hidden]" : tc.expectedOutput(),
                        res.errorOutput()
                ));
                break;
            }

            String actual = res.output() == null ? "" : res.output().trim();
            String expected = tc.expectedOutput() == null ? "" : tc.expectedOutput().trim();
            boolean ok = actual.equals(expected) && "SUCCESS".equals(res.statusMessage());
            if (ok) passed++;

            outcomes.add(new TestCaseOutcomeDto(
                    i + 1,
                    tc.hidden(),
                    ok,
                    tc.hidden() ? "[Hidden]" : expected,
                    tc.hidden() && !ok ? "Output did not match hidden test expectation." : actual
            ));
        }

        if ("ACCEPTED".equals(finalStatus) && passed < cases.size()) {
            finalStatus = "WRONG_ANSWER";
        }

        CodingSubmission saved = submissionRepository.save(new CodingSubmission(
                challenge.getId(),
                userId,
                language,
                sourceCode,
                finalStatus,
                passed,
                cases.size(),
                lastStdout,
                lastStderr,
                lastCpu,
                lastMem,
                writeJson(outcomes)
        ));

        if ("ACCEPTED".equals(finalStatus) && passed == cases.size()) {
            gamificationService.recordStudyActivity(userId, 25);
            gamificationService.awardBadgeIfMissing(userId, "FIRST_CODE_PASS");
        }

        return toSubmissionDto(saved, outcomes, remainingQuota(userId));
    }

    @Transactional(readOnly = true)
    public List<SubmissionResponseDto> listSubmissions(UUID userId) {
        int quota = remainingQuota(userId);
        return submissionRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .limit(20)
                .map(s -> toSubmissionDto(s, readOutcomes(s.getResultsJson()), quota))
                .toList();
    }

    private CodingChallenge createDefaultChallenge(UUID userId, UUID subjectId, UUID topicId, String topicTitle) {
        List<TestCaseSpec> tests = List.of(
                new TestCaseSpec("5\n1 2 3 4 5\n", "15", false),
                new TestCaseSpec("4\n10 -2 7 5\n", "20", false),
                new TestCaseSpec("1\n42\n", "42", true)
        );
        String prompt = "Topic Practice (" + topicTitle + "): Read an integer N followed by N space-separated integers from standard input, and print their sum.";
        return challengeRepository.save(new CodingChallenge(
                userId, subjectId, topicId,
                "Sum of Sequence — " + topicTitle,
                prompt,
                "java",
                writeJson(defaultStarterMap()),
                writeJson(tests),
                1
        ));
    }

    private Map<String, String> defaultStarterMap() {
        return Map.of(
                "java", "import java.util.*;\n\npublic class Main {\n  public static void main(String[] args) {\n    Scanner sc = new Scanner(System.in);\n    if (!sc.hasNextInt()) return;\n    int n = sc.nextInt();\n    long sum = 0;\n    for (int i = 0; i < n; i++) sum += sc.nextLong();\n    System.out.println(sum);\n  }\n}\n",
                "python3", "import sys\ndata = list(map(int, sys.stdin.read().split()))\nif data:\n    n = data[0]\n    print(sum(data[1:1+n]))\n",
                "cpp17", "#include <iostream>\nusing namespace std;\nint main() {\n  int n; if (!(cin >> n)) return 0;\n  long long sum = 0, x;\n  for (int i = 0; i < n; i++) { cin >> x; sum += x; }\n  cout << sum << endl;\n  return 0;\n}\n",
                "nodejs", "const fs = require('fs');\nconst nums = fs.readFileSync(0, 'utf8').trim().split(/\\s+/).map(Number);\nif (nums.length && !Number.isNaN(nums[0])) {\n  const n = nums[0];\n  console.log(nums.slice(1, 1 + n).reduce((a, b) => a + b, 0));\n}\n",
                "c", "#include <stdio.h>\nint main() {\n  int n; if (scanf(\"%d\", &n) != 1) return 0;\n  long long sum = 0, x;\n  for (int i = 0; i < n; i++) { scanf(\"%lld\", &x); sum += x; }\n  printf(\"%lld\\n\", sum);\n  return 0;\n}\n"
        );
    }

    private ChallengePublicDto toPublicChallenge(CodingChallenge c) {
        List<TestCaseSpec> all = readTestCases(c.getTestCasesJson());
        List<TestCaseSpec> sample = all.stream().filter(t -> !t.hidden()).toList();
        int hiddenCount = (int) all.stream().filter(TestCaseSpec::hidden).count();
        return new ChallengePublicDto(
                c.getId(), c.getSubjectId(), c.getTopicId(), c.getTitle(), c.getPrompt(),
                c.getLanguageDefault(), readStarterCode(c.getStarterCodeJson()), sample, hiddenCount, c.getDifficulty()
        );
    }

    private SubmissionResponseDto toSubmissionDto(CodingSubmission s, List<TestCaseOutcomeDto> outcomes, int quota) {
        return new SubmissionResponseDto(
                s.getId(), s.getChallengeId(), s.getLanguage(), s.getStatus(),
                s.getPassedCount(), s.getTotalCount(), s.getStdout(), s.getStderr(),
                s.getCpuTimeSec(), s.getMemoryKb(), quota, outcomes, s.getCreatedAt()
        );
    }

    private String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            return "{}";
        }
    }

    private Map<String, String> readStarterCode(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return defaultStarterMap();
        }
    }

    private List<TestCaseSpec> readTestCases(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private List<TestCaseOutcomeDto> readOutcomes(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }
}
