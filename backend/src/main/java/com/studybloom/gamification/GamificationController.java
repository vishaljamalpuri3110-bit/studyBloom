package com.studybloom.gamification;

import com.studybloom.identity.CurrentStudentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/gamification")
public class GamificationController {

    private final GamificationService gamificationService;
    private final CurrentStudentService currentStudentService;

    public GamificationController(
            GamificationService gamificationService,
            CurrentStudentService currentStudentService
    ) {
        this.gamificationService = gamificationService;
        this.currentStudentService = currentStudentService;
    }

    @GetMapping("/summary")
    public GamificationService.GamificationSummaryDto summary() {
        return gamificationService.getSummary(currentStudentService.requireUserId());
    }

    @GetMapping("/leaderboard")
    public List<GamificationService.LeaderboardEntryDto> leaderboard() {
        return gamificationService.getLeaderboard(currentStudentService.requireUserId());
    }
}
