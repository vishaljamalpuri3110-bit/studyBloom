package com.studybloom.battles;

import com.studybloom.identity.CurrentStudentService;
import com.studybloom.identity.StudentPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.UUID;

@RestController
@RequestMapping("/api/battles")
public class BattleController {

    public record CreateRoomRequest(@NotNull UUID subjectId, @Size(max = 160) String title) {}
    public record ReadyRequest(boolean ready) {}
    public record BattleAnswerRequest(int questionIdx, String selectedOption) {}

    private final BattleService battleService;
    private final CurrentStudentService currentStudentService;

    public BattleController(BattleService battleService, CurrentStudentService currentStudentService) {
        this.battleService = battleService;
        this.currentStudentService = currentStudentService;
    }

    @PostMapping("/rooms")
    @ResponseStatus(HttpStatus.CREATED)
    public BattleService.RoomStateDto createRoom(@Valid @RequestBody CreateRoomRequest req) {
        return battleService.createRoom(currentStudentService.requireUserId(), req.subjectId(), req.title());
    }

    @PostMapping("/rooms/{code}/join")
    public BattleService.RoomStateDto join(@PathVariable String code) {
        return battleService.joinRoom(currentStudentService.requireUserId(), code);
    }

    @PostMapping("/rooms/{code}/ready")
    public BattleService.RoomStateDto ready(@PathVariable String code, @RequestBody ReadyRequest req) {
        return battleService.setReady(currentStudentService.requireUserId(), code, req.ready());
    }

    @PostMapping("/rooms/{code}/advance")
    public BattleService.RoomStateDto advance(@PathVariable String code) {
        return battleService.startOrAdvance(currentStudentService.requireUserId(), code);
    }

    @PostMapping("/rooms/{code}/answer")
    public BattleService.RoomStateDto answer(@PathVariable String code, @Valid @RequestBody BattleAnswerRequest req) {
        return battleService.submitAnswer(currentStudentService.requireUserId(), code, req.questionIdx(), req.selectedOption());
    }

    @GetMapping("/rooms/{code}")
    public BattleService.RoomStateDto state(@PathVariable String code) {
        return battleService.getState(currentStudentService.requireUserId(), code);
    }

    @MessageMapping("/battle/{code}/answer")
    public void wsAnswer(
            @DestinationVariable String code,
            @Payload BattleAnswerRequest req,
            Principal principal
    ) {
        if (principal instanceof Authentication auth && auth.getPrincipal() instanceof StudentPrincipal sp) {
            battleService.submitAnswer(sp.getUserId(), code, req.questionIdx(), req.selectedOption());
        }
    }
}
