package com.studybloom.mastery;

import com.studybloom.identity.CurrentStudentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/mastery")
public class MasteryController {

    private final MasteryService masteryService;
    private final CurrentStudentService currentStudentService;

    public MasteryController(MasteryService masteryService, CurrentStudentService currentStudentService) {
        this.masteryService = masteryService;
        this.currentStudentService = currentStudentService;
    }

    @GetMapping("/subjects/{subjectId}")
    public MasteryService.SubjectReadinessDto getSubjectMastery(@PathVariable UUID subjectId) {
        return masteryService.getSubjectReadiness(currentStudentService.requireUserId(), subjectId);
    }

    @GetMapping("/topics/{topicId}/history")
    public List<MasteryHistory> getTopicHistory(@PathVariable UUID topicId) {
        return masteryService.getTopicHistory(currentStudentService.requireUserId(), topicId);
    }
}
