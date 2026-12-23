package com.studybloom.planner;

import com.studybloom.identity.CurrentStudentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class PlannerController {

    public record GeneratePlanRequest(LocalDate examDate, Integer dailyStudyMinutes) {
        public GeneratePlanRequest(LocalDate examDate) {
            this(examDate, null);
        }
    }
    public record ToggleItemRequest(boolean completed) {}
    public record LogSessionRequest(
            @NotNull UUID subjectId,
            UUID topicId,
            @Min(1) @Max(360) int durationMinutes,
            @NotBlank @Size(max = 240) String label
    ) {}

    private final PlannerService plannerService;
    private final CurrentStudentService currentStudentService;

    public PlannerController(PlannerService plannerService, CurrentStudentService currentStudentService) {
        this.plannerService = plannerService;
        this.currentStudentService = currentStudentService;
    }

    @PostMapping("/api/planner/subjects/{subjectId}/generate")
    public PlannerService.StudyPlanResponse generatePlan(
            @PathVariable UUID subjectId,
            @RequestBody(required = false) GeneratePlanRequest req
    ) {
        return plannerService.generatePlan(
                currentStudentService.requireUserId(),
                subjectId,
                req != null ? req.examDate() : null,
                req != null ? req.dailyStudyMinutes() : null
        );
    }

    @GetMapping("/api/planner/subjects/{subjectId}")
    public PlannerService.StudyPlanResponse getPlan(@PathVariable UUID subjectId) {
        return plannerService.getPlanForSubject(currentStudentService.requireUserId(), subjectId);
    }

    @PatchMapping("/api/planner/items/{itemId}")
    public PlannerService.PlanItemDto toggleItem(
            @PathVariable UUID itemId,
            @RequestBody ToggleItemRequest req
    ) {
        return plannerService.toggleItemCompletion(currentStudentService.requireUserId(), itemId, req.completed());
    }

    @PostMapping("/api/planner/reschedule-missed")
    public Map<String, Integer> rescheduleMissed() {
        int count = plannerService.rescheduleMissedToToday(currentStudentService.requireUserId());
        return Map.of("rescheduledCount", count);
    }

    @PostMapping("/api/planner/sessions")
    public StudySession logSession(@Valid @RequestBody LogSessionRequest req) {
        return plannerService.logSession(
                currentStudentService.requireUserId(), req.subjectId(), req.topicId(), req.durationMinutes(), req.label()
        );
    }

    @GetMapping("/api/planner/sessions")
    public List<StudySession> listSessions() {
        return plannerService.listSessions(currentStudentService.requireUserId());
    }

    @GetMapping("/api/war-room/subjects/{subjectId}")
    public PlannerService.WarRoomResponse getWarRoom(@PathVariable UUID subjectId) {
        return plannerService.getWarRoom(currentStudentService.requireUserId(), subjectId);
    }
}
