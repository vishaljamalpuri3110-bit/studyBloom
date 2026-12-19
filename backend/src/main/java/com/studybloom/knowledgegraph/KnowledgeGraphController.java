package com.studybloom.knowledgegraph;

import com.studybloom.identity.CurrentStudentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/knowledge-graph")
public class KnowledgeGraphController {

    private final KnowledgeGraphService graphService;
    private final CurrentStudentService currentStudentService;

    public KnowledgeGraphController(
            KnowledgeGraphService graphService,
            CurrentStudentService currentStudentService
    ) {
        this.graphService = graphService;
        this.currentStudentService = currentStudentService;
    }

    @GetMapping("/subjects/{subjectId}")
    public KnowledgeGraphService.KnowledgeGraphDto getGraph(@PathVariable UUID subjectId) {
        return graphService.buildGraph(currentStudentService.requireUserId(), subjectId);
    }
}
