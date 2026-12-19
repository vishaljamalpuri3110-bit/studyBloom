package com.studybloom.viva;

import com.studybloom.identity.CurrentStudentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/viva")
public class VivaController {

    public record StartVivaRequest(@NotNull UUID topicId, int maxRounds) {}
    public record RespondVivaRequest(@NotBlank @Size(max = 5000) String response) {}

    private final VivaService vivaService;
    private final CurrentStudentService currentStudentService;

    public VivaController(VivaService vivaService, CurrentStudentService currentStudentService) {
        this.vivaService = vivaService;
        this.currentStudentService = currentStudentService;
    }

    @PostMapping("/start")
    public VivaService.VivaSessionDto start(@Valid @RequestBody StartVivaRequest req) {
        return vivaService.startSession(currentStudentService.requireUserId(), req.topicId(), req.maxRounds());
    }

    @PostMapping("/{sessionId}/respond")
    public VivaService.VivaSessionDto respond(
            @PathVariable UUID sessionId,
            @Valid @RequestBody RespondVivaRequest req
    ) {
        return vivaService.submitResponse(currentStudentService.requireUserId(), sessionId, req.response());
    }

    @GetMapping("/history")
    public List<VivaService.VivaSessionDto> history() {
        return vivaService.history(currentStudentService.requireUserId());
    }
}
