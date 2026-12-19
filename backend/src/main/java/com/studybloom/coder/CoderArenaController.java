package com.studybloom.coder;

import com.studybloom.identity.CurrentStudentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/coder-arena")
public class CoderArenaController {

    public record CreateChallengeRequest(
            @NotNull UUID subjectId,
            UUID topicId,
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 4000) String prompt,
            Map<String, String> starterCode,
            @NotEmpty List<CoderArenaService.TestCaseSpec> testCases,
            int difficulty
    ) {}

    public record SubmitCodeRequest(
            @NotNull UUID challengeId,
            @NotBlank String language,
            @NotBlank @Size(max = 50000) String sourceCode,
            @Size(max = 10000) String customStdin,
            boolean runOnly
    ) {}

    private final CoderArenaService coderService;
    private final CurrentStudentService currentStudentService;

    public CoderArenaController(CoderArenaService coderService, CurrentStudentService currentStudentService) {
        this.coderService = coderService;
        this.currentStudentService = currentStudentService;
    }

    @GetMapping("/runtimes")
    public Map<String, Object> runtimes() {
        UUID userId = currentStudentService.requireUserId();
        return Map.of(
                "languages", coderService.listRuntimes(),
                "remainingDailyQuota", coderService.remainingQuota(userId),
                "jdoodleConfigured", coderService.isExecutionConfigured()
        );
    }

    @GetMapping("/challenges")
    public List<CoderArenaService.ChallengePublicDto> challenges(
            @RequestParam UUID subjectId,
            @RequestParam(required = false) UUID topicId
    ) {
        return coderService.listOrBootstrapChallenges(currentStudentService.requireUserId(), subjectId, topicId);
    }

    @PostMapping("/challenges")
    @ResponseStatus(HttpStatus.CREATED)
    public CoderArenaService.ChallengePublicDto createChallenge(@Valid @RequestBody CreateChallengeRequest req) {
        return coderService.createChallenge(
                currentStudentService.requireUserId(),
                req.subjectId(), req.topicId(), req.title(), req.prompt(),
                req.starterCode(), req.testCases(), req.difficulty()
        );
    }

    @PostMapping("/submit")
    public CoderArenaService.SubmissionResponseDto submit(@Valid @RequestBody SubmitCodeRequest req) {
        return coderService.submitSolution(
                currentStudentService.requireUserId(),
                req.challengeId(), req.language(), req.sourceCode(), req.customStdin(), req.runOnly()
        );
    }

    @GetMapping("/submissions")
    public List<CoderArenaService.SubmissionResponseDto> submissions() {
        return coderService.listSubmissions(currentStudentService.requireUserId());
    }
}
