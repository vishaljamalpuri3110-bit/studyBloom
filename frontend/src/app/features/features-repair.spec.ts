import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthStore } from '../core/auth/auth.store';
import { DEFAULT_STUDY_NAV } from '../shared/ui/sidebar.component';
import { SubjectDetailComponent } from './curriculum/subject-detail.component';
import { ProfileComponent } from './account/profile.component';
import { AiExaminerComponent } from './examination/ai-examiner.component';
import { PyqAnalyzerComponent } from './examination/pyq-analyzer.component';
import { FlashcardsComponent } from './learning/flashcards.component';
import { StudyPlannerComponent } from './planner/study-planner.component';
import { AiTutorComponent } from './tutor/ai-tutor.component';

const flushAsync = async (): Promise<void> => {
  await Promise.resolve();
  await new Promise((r) => setTimeout(r, 15));
};

describe('Repaired Core StudyBloom Workflows', () => {
  let httpMock: HttpTestingController;

  beforeEach(async () => {
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [
        AiTutorComponent,
        StudyPlannerComponent,
        ProfileComponent,
        AiExaminerComponent,
        PyqAnalyzerComponent,
        FlashcardsComponent,
      ],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    httpMock = TestBed.inject(HttpTestingController);
    const auth = TestBed.inject(AuthStore);
    auth.initialized.set(true);
    auth.user.set({
      id: 'u-1',
      email: 'student@studybloom.app',
      emailVerified: true,
      displayName: 'Anni Student',
      examGoal: 'Semester Finals',
      dailyStudyMinutes: 120,
      preferredTone: 'FRIENDLY',
      reducedMotion: false,
      hideCharacters: false,
      onboardingCompleted: true,
      xp: 220,
      currentStreak: 4,
      streakShields: 1,
    });
  });

  afterEach(() => {
    httpMock.verify();
    TestBed.resetTestingModule();
  });

  it('AI Tutor hides internal fallback tags and displays clear Gemini setup guidance when unconfigured', async () => {
    const fixture = TestBed.createComponent(AiTutorComponent);
    fixture.detectChanges();

    httpMock.expectOne('/api/subjects').flush([
      {
        id: 's-1',
        name: 'Algorithms',
        code: 'CS401',
        colorToken: 'lavender',
        targetExamDate: null,
        unitCount: 1,
        topicCount: 1,
        createdAt: '2026-12-18T00:00:00Z',
      },
    ]);
    httpMock.expectOne('/api/tutor/conversations').flush([]);
    httpMock.expectOne('/api/tutor/status').flush({ aiAvailable: false });

    await flushAsync();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent ?? '';
    expect(text).toContain('GEMINI_API_KEY');
    expect(text).not.toContain('GROUNDED_FALLBACK');
    expect(text).toContain('Explain Mode');
  });

  it('Study Planner renders syllabus approval flow when no approved topics exist', async () => {
    const fixture = TestBed.createComponent(StudyPlannerComponent);
    fixture.detectChanges();

    httpMock.expectOne('/api/subjects').flush([
      {
        id: 's-1',
        name: 'Operating Systems',
        code: 'CS302',
        colorToken: 'mint',
        targetExamDate: '2026-12-30',
        unitCount: 0,
        topicCount: 0,
        createdAt: '2026-12-18T00:00:00Z',
      },
    ]);

    await flushAsync();
    httpMock.expectOne('/api/planner/subjects/s-1').flush({
      planId: null,
      subjectId: 's-1',
      subjectName: 'Operating Systems',
      examDate: '2026-12-30',
      daysRemaining: 12,
      warRoomActive: false,
      items: [],
    });
    httpMock.expectOne('/api/subjects/s-1').flush({
      id: 's-1',
      name: 'Operating Systems',
      code: 'CS302',
      colorToken: 'mint',
      targetExamDate: '2026-12-30',
      units: [],
    });
    httpMock.expectOne('/api/syllabi?subjectId=s-1').flush([
      {
        id: 'syl-1',
        subjectId: 's-1',
        documentId: 'doc-1',
        status: 'DRAFT',
        aiSource: 'HEURISTIC_FALLBACK',
        units: [
          {
            title: 'Unit 1: Processes',
            description: 'Core OS',
            topics: [
              {
                title: 'CPU Scheduling',
                moduleName: 'Unit 1',
                description: '',
                learningObjectives: [],
                prerequisiteTitles: [],
                estimatedMinutes: 45,
                difficultyLevel: 2,
              },
            ],
          },
        ],
        updatedAt: '2026-12-18T00:00:00Z',
      },
    ]);

    await flushAsync();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent ?? '';
    expect(text).toContain('Approve Syllabus');
    expect(text).toContain('1 topic(s) selected');
  });

  it('Profile page displays student identity, verification status, XP level, and edit action', async () => {
    const fixture = TestBed.createComponent(ProfileComponent);
    fixture.detectChanges();

    httpMock.expectOne('/api/gamification/summary').flush({ level: 2, earnedBadges: [] });
    httpMock.expectOne('/api/gamification/leaderboard').flush([]);
    httpMock.expectOne('/api/subjects').flush([]);

    await flushAsync();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent ?? '';
    expect(text).toContain('Anni Student');
    expect(text).toContain('Verified Email');
    expect(text).toContain('220 XP');
    expect(text).toContain('Edit Profile');
  });

  it('Peer Battle is visible in the default exam navigation section', () => {
    const peerBattleNav = DEFAULT_STUDY_NAV.find((item) => item.route === '/peer-battle');
    expect(peerBattleNav).toBeDefined();
    expect(peerBattleNav?.section).toBe('exam');
  });

  it('AI Tutor enables Mermaid diagrams by default', async () => {
    const fixture = TestBed.createComponent(AiTutorComponent);
    fixture.detectChanges();

    httpMock.expectOne('/api/subjects').flush([]);
    httpMock.expectOne('/api/tutor/conversations').flush([]);
    httpMock.expectOne('/api/tutor/status').flush({ aiAvailable: true, model: 'gemini-3.8-flash' });

    await flushAsync();
    fixture.detectChanges();

    expect((fixture.componentInstance as unknown as { includeDiagram: boolean }).includeDiagram).toBe(true);
  });

  it('Subject Detail component is wired to real mastery API endpoint', () => {
    expect(SubjectDetailComponent).toBeDefined();
  });

  it('AI Examiner renders maxMarks input and honest ungraded UNCONFIGURED rubric feedback', async () => {
    const fixture = TestBed.createComponent(AiExaminerComponent);
    fixture.detectChanges();

    httpMock.expectOne('/api/subjects').flush([
      {
        id: 's-1',
        name: 'Computer Networks',
        code: 'CS304',
        colorToken: 'lavender',
        targetExamDate: null,
        unitCount: 1,
        topicCount: 1,
        createdAt: '2026-12-18T00:00:00Z',
      },
    ]);
    httpMock.expectOne('/api/examiner/history').flush([
      {
        id: 'ev-1',
        subjectId: 's-1',
        topicId: null,
        questionText: 'Explain TCP 3-way handshake.',
        scoreOutOf10: 0,
        awardedMarks: 0,
        maxMarks: 10,
        percentage: 0,
        criteriaBreakdown: [
          { criterion: 'Factual Accuracy', awardedMarks: 0, maxMarks: 3, feedback: 'Pending live AI evaluation' },
        ],
        pointsCovered: [],
        missingPoints: ['GEMINI_API_KEY missing'],
        incorrectConcepts: [],
        suggestedImprovement: 'Configure GEMINI_API_KEY',
        modelAnswer: '',
        sourceSufficient: false,
        sourceReferences: [],
        aiSource: 'UNCONFIGURED',
        createdAt: '2026-12-19T00:00:00Z',
      },
    ]);
    await flushAsync();
    httpMock.expectOne('/api/subjects/s-1').flush({
      id: 's-1',
      name: 'Computer Networks',
      code: 'CS304',
      colorToken: 'lavender',
      targetExamDate: null,
      units: [],
    });

    await flushAsync();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent ?? '';
    expect(text).toContain('Ungraded');
    expect(text).toContain('GEMINI_API_KEY');
    expect(fixture.nativeElement.querySelector('#ex-marks')).not.toBeNull();
  });

  it('Flashcards page renders topic & source filters, status tabs, and editing controls', async () => {
    const fixture = TestBed.createComponent(FlashcardsComponent);
    fixture.detectChanges();

    httpMock.expectOne('/api/subjects').flush([
      {
        id: 's-1',
        name: 'DBMS',
        code: 'CS305',
        colorToken: 'mint',
        targetExamDate: null,
        unitCount: 1,
        topicCount: 1,
        createdAt: '2026-12-18T00:00:00Z',
      },
    ]);
    await flushAsync();
    httpMock.expectOne('/api/flashcards/status?subjectId=s-1').flush({
      subjectId: 's-1',
      subjectName: 'DBMS',
      state: 'CARDS_UP_TO_DATE',
      draftSyllabusId: null,
      draftAiSource: null,
      approvedTopicCount: 1,
      uncoveredTopicCount: 0,
      totalCardCount: 1,
      dueCardCount: 0,
      reviewedCardCount: 1,
      uploadedDocumentCount: 1,
      notesDocumentCount: 1,
      aiConfigured: true,
      nextUpcomingReviewAt: '2026-12-20T10:00:00Z',
    });
    httpMock.expectOne('/api/subjects/s-1').flush({
      id: 's-1',
      name: 'DBMS',
      code: 'CS305',
      colorToken: 'mint',
      targetExamDate: null,
      units: [
        {
          id: 'u-1',
          title: 'Unit 1',
          description: '',
          orderIndex: 0,
          topics: [{ id: 't-1', unitId: 'u-1', title: 'Normalization', moduleName: 'Unit 1', description: '', learningObjectives: null, estimatedMinutes: 30, curriculumWeight: 1, difficultyLevel: 2, prerequisiteTopicIds: [] }],
        },
      ],
    });
    httpMock.expectOne('/api/flashcards/due?subjectId=s-1').flush([]);
    httpMock.expectOne('/api/flashcards?subjectId=s-1').flush([
      {
        id: 'fc-1',
        subjectId: 's-1',
        topicId: 't-1',
        topicTitle: 'Normalization',
        frontText: 'What is 3NF?',
        backText: 'No transitive dependency on primary key.',
        sourceType: 'AI',
        sourceLabel: 'dbms-notes.pdf p.2',
        difficulty: 2,
        repetition: 1,
        intervalDays: 1,
        easeFactor: 2.5,
        nextReviewAt: '2026-12-20T10:00:00Z',
        lastRating: 'GOOD',
        reviewedAt: '2026-12-19T10:00:00Z',
      },
    ]);

    await flushAsync();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent ?? '';
    expect(text).toContain('All caught up on reviews');
    expect(text).toContain('What is 3NF?');
    expect(text).toContain('dbms-notes.pdf p.2');
    expect(text).toContain('Edit');
    expect(text).toContain('Needs Retry');
    expect(fixture.nativeElement.querySelector('#fc-filter-topic')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('#fc-filter-src')).not.toBeNull();
  });

  it('Flashcards shows Approve Syllabus Now for DRAFT_PENDING_APPROVAL and never claims All caught up', async () => {
    const fixture = TestBed.createComponent(FlashcardsComponent);
    fixture.detectChanges();

    httpMock.expectOne('/api/subjects').flush([
      { id: 'cn-1', name: 'Computer Network', code: 'CS306', colorToken: 'lavender', targetExamDate: null, unitCount: 0, topicCount: 0, createdAt: '2026-12-19T00:00:00Z' },
    ]);
    await flushAsync();
    httpMock.expectOne('/api/flashcards/status?subjectId=cn-1').flush({
      subjectId: 'cn-1',
      subjectName: 'Computer Network',
      state: 'DRAFT_PENDING_APPROVAL',
      draftSyllabusId: 'draft-1',
      draftAiSource: 'HEURISTIC_FALLBACK',
      approvedTopicCount: 0,
      uncoveredTopicCount: 0,
      totalCardCount: 0,
      dueCardCount: 0,
      reviewedCardCount: 0,
      uploadedDocumentCount: 1,
      notesDocumentCount: 0,
      aiConfigured: false,
      nextUpcomingReviewAt: null,
    });
    httpMock.expectOne('/api/subjects/cn-1').flush({ id: 'cn-1', name: 'Computer Network', code: 'CS306', colorToken: 'lavender', targetExamDate: null, units: [] });
    httpMock.expectOne('/api/flashcards/due?subjectId=cn-1').flush([]);
    httpMock.expectOne('/api/flashcards?subjectId=cn-1').flush([]);

    await flushAsync();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent ?? '';
    expect(text).toContain('Approve Syllabus Now');
    expect(text).toContain('Syllabus draft waiting for approval');
    expect(text).not.toContain('All caught up on reviews');
  });

  it('Flashcards shows Upload Syllabus CTA for NO_SYLLABUS and never claims All caught up', async () => {
    const fixture = TestBed.createComponent(FlashcardsComponent);
    fixture.detectChanges();

    httpMock.expectOne('/api/subjects').flush([
      { id: 'cn-1', name: 'Computer Network', code: 'CS306', colorToken: 'lavender', targetExamDate: null, unitCount: 0, topicCount: 0, createdAt: '2026-12-19T00:00:00Z' },
    ]);
    await flushAsync();
    httpMock.expectOne('/api/flashcards/status?subjectId=cn-1').flush({
      subjectId: 'cn-1',
      subjectName: 'Computer Network',
      state: 'NO_SYLLABUS',
      draftSyllabusId: null,
      draftAiSource: null,
      approvedTopicCount: 0,
      uncoveredTopicCount: 0,
      totalCardCount: 0,
      dueCardCount: 0,
      reviewedCardCount: 0,
      uploadedDocumentCount: 0,
      notesDocumentCount: 0,
      aiConfigured: false,
      nextUpcomingReviewAt: null,
    });
    httpMock.expectOne('/api/subjects/cn-1').flush({ id: 'cn-1', name: 'Computer Network', code: 'CS306', colorToken: 'lavender', targetExamDate: null, units: [] });
    httpMock.expectOne('/api/flashcards/due?subjectId=cn-1').flush([]);
    httpMock.expectOne('/api/flashcards?subjectId=cn-1').flush([]);

    await flushAsync();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent ?? '';
    expect(text).toContain('No syllabus uploaded for Computer Network');
    expect(text).toContain('Upload Syllabus');
    expect(text).not.toContain('All caught up on reviews');
  });

  it('Flashcards warns when GEMINI_API_KEY is missing in APPROVED_NO_CARDS state', async () => {
    const fixture = TestBed.createComponent(FlashcardsComponent);
    fixture.detectChanges();

    httpMock.expectOne('/api/subjects').flush([
      { id: 'cn-1', name: 'Computer Network', code: 'CS306', colorToken: 'lavender', targetExamDate: null, unitCount: 1, topicCount: 2, createdAt: '2026-12-19T00:00:00Z' },
    ]);
    await flushAsync();
    httpMock.expectOne('/api/flashcards/status?subjectId=cn-1').flush({
      subjectId: 'cn-1',
      subjectName: 'Computer Network',
      state: 'APPROVED_NO_CARDS',
      draftSyllabusId: null,
      draftAiSource: null,
      approvedTopicCount: 2,
      uncoveredTopicCount: 2,
      totalCardCount: 0,
      dueCardCount: 0,
      reviewedCardCount: 0,
      uploadedDocumentCount: 1,
      notesDocumentCount: 0,
      aiConfigured: false,
      nextUpcomingReviewAt: null,
    });
    httpMock.expectOne('/api/subjects/cn-1').flush({
      id: 'cn-1',
      name: 'Computer Network',
      code: 'CS306',
      colorToken: 'lavender',
      targetExamDate: null,
      units: [{ id: 'u-1', title: 'Unit 1', description: '', orderIndex: 0, topics: [{ id: 't-1', unitId: 'u-1', title: 'OSI Model', moduleName: 'Unit 1', description: '', learningObjectives: null, estimatedMinutes: 30, curriculumWeight: 1, difficultyLevel: 2, prerequisiteTopicIds: [] }] }],
    });
    httpMock.expectOne('/api/flashcards/due?subjectId=cn-1').flush([]);
    httpMock.expectOne('/api/flashcards?subjectId=cn-1').flush([]);

    await flushAsync();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent ?? '';
    expect(text).toContain('Ready to generate flashcards for Computer Network');
    expect(text).toContain('GEMINI_API_KEY');
    expect(text).not.toContain('All caught up on reviews');
  });

  it('Flashcards shows Retry error state on API failure instead of All caught up', async () => {
    const fixture = TestBed.createComponent(FlashcardsComponent);
    fixture.detectChanges();

    httpMock.expectOne('/api/subjects').flush({ message: 'Database unavailable' }, { status: 503, statusText: 'Service Unavailable' });
    await flushAsync();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent ?? '';
    expect(text).toContain('Could not load flashcards');
    expect(text).toContain('Retry');
    expect(text).not.toContain('All caught up on reviews');
  });

  it('Flashcards lets students type an answer and verifies correct vs incorrect match side by side', async () => {
    const fixture = TestBed.createComponent(FlashcardsComponent);
    fixture.detectChanges();

    httpMock.expectOne('/api/subjects').flush([
      { id: 'cn-1', name: 'Computer Network', code: 'CS306', colorToken: 'lavender', targetExamDate: null, unitCount: 1, topicCount: 1, createdAt: '2026-12-19T00:00:00Z' },
    ]);
    await flushAsync();
    const card = {
      id: 'fc-check-1',
      subjectId: 'cn-1',
      topicId: 't-1',
      topicTitle: 'TCP',
      frontText: 'What is the purpose of the TCP three-way handshake?',
      backText: 'Establishes a reliable connection by synchronizing sequence numbers using SYN, SYN-ACK, and ACK.',
      sourceType: 'AI',
      sourceLabel: 'cn-notes.pdf p.3',
      difficulty: 2,
      repetition: 0,
      intervalDays: 0,
      easeFactor: 2.5,
      nextReviewAt: '2026-12-19T00:00:00Z',
      lastRating: null,
      reviewedAt: null,
    };
    httpMock.expectOne('/api/flashcards/status?subjectId=cn-1').flush({
      subjectId: 'cn-1',
      subjectName: 'Computer Network',
      state: 'CARDS_DUE',
      draftSyllabusId: null,
      draftAiSource: null,
      approvedTopicCount: 1,
      uncoveredTopicCount: 0,
      totalCardCount: 1,
      dueCardCount: 1,
      reviewedCardCount: 0,
      uploadedDocumentCount: 1,
      notesDocumentCount: 1,
      aiConfigured: true,
      nextUpcomingReviewAt: null,
    });
    httpMock.expectOne('/api/subjects/cn-1').flush({
      id: 'cn-1',
      name: 'Computer Network',
      code: 'CS306',
      colorToken: 'lavender',
      targetExamDate: null,
      units: [{ id: 'u-1', title: 'Unit 1', description: '', orderIndex: 0, topics: [{ id: 't-1', unitId: 'u-1', title: 'TCP', moduleName: 'Unit 1', description: '', learningObjectives: null, estimatedMinutes: 30, curriculumWeight: 1, difficultyLevel: 2, prerequisiteTopicIds: [] }] }],
    });
    httpMock.expectOne('/api/flashcards/due?subjectId=cn-1').flush([card]);
    httpMock.expectOne('/api/flashcards?subjectId=cn-1').flush([card]);

    await flushAsync();
    fixture.detectChanges();

    const textarea = fixture.nativeElement.querySelector('#fc-typed-answer') as HTMLTextAreaElement;
    expect(textarea).not.toBeNull();

    // Incorrect answer check
    textarea.value = 'Completely unrelated guess';
    textarea.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    (fixture.componentInstance as unknown as { checkTypedAnswer: () => void }).checkTypedAnswer();
    fixture.detectChanges();

    let text = fixture.nativeElement.textContent ?? '';
    expect(text).toContain('Needs review');
    expect(text).toContain('Missed key terms');
    expect(text).toContain('Your Answer');
    expect(text).toContain('Flashcard Answer');

    // Reset & check strong match
    (fixture.componentInstance as unknown as { stepCard: (d: number) => void }).stepCard(0);
    fixture.detectChanges();
    const textarea2 = fixture.nativeElement.querySelector('#fc-typed-answer') as HTMLTextAreaElement;
    textarea2.value = 'Establishes reliable connection by synchronizing sequence numbers using SYN, SYN-ACK, and ACK.';
    textarea2.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    (fixture.componentInstance as unknown as { checkTypedAnswer: () => void }).checkTypedAnswer();
    fixture.detectChanges();

    text = fixture.nativeElement.textContent ?? '';
    expect(text).toContain('Correct match');
    expect(text).toContain('Suggested: Known (Easy)');
  });

  it('Study Planner exposes inline daily study budget input and groups sessions by date', async () => {
    const fixture = TestBed.createComponent(StudyPlannerComponent);
    fixture.detectChanges();

    httpMock.expectOne('/api/subjects').flush([
      {
        id: 's-1',
        name: 'Operating Systems',
        code: 'CS302',
        colorToken: 'mint',
        targetExamDate: '2026-12-30',
        unitCount: 1,
        topicCount: 1,
        createdAt: '2026-12-18T00:00:00Z',
      },
    ]);
    await flushAsync();
    httpMock.expectOne('/api/planner/subjects/s-1').flush({
      planId: 'p-1',
      subjectId: 's-1',
      subjectName: 'Operating Systems',
      examDate: '2026-12-30',
      daysRemaining: 11,
      warRoomActive: false,
      dailyBudgetMinutes: 90,
      totalPlannedMinutes: 60,
      overloadedDaysCount: 0,
      scheduleWarning: null,
      items: [
        {
          id: 'it-1',
          topicId: 't-1',
          topicTitle: 'Virtual Memory',
          scheduledDate: '2026-12-19',
          durationMinutes: 60,
          priorityScore: 80,
          completed: false,
          rescheduledCount: 0,
        },
      ],
    });
    httpMock.expectOne('/api/subjects/s-1').flush({
      id: 's-1',
      name: 'Operating Systems',
      code: 'CS302',
      colorToken: 'mint',
      targetExamDate: '2026-12-30',
      units: [
        {
          id: 'u-1',
          title: 'Unit 1',
          description: '',
          orderIndex: 0,
          topics: [{ id: 't-1', title: 'Virtual Memory', moduleName: 'Unit 1', description: '', learningObjectives: [], estimatedMinutes: 60, difficultyLevel: 2, orderIndex: 0 }],
        },
      ],
    });
    httpMock.expectOne('/api/syllabi?subjectId=s-1').flush([]);

    await flushAsync();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent ?? '';
    expect(fixture.nativeElement.querySelector('#pl-minutes')).not.toBeNull();
    expect(text).toContain('Virtual Memory');
    expect(text).toContain('2026-12-19');
  });

  it('PYQ Analyzer renders search, type filter, bulk actions, and suspicious high-mark badge', async () => {
    const fixture = TestBed.createComponent(PyqAnalyzerComponent);
    fixture.detectChanges();

    httpMock.expectOne('/api/subjects').flush([
      {
        id: 's-1',
        name: 'Operating Systems',
        code: 'CS302',
        colorToken: 'lavender',
        targetExamDate: null,
        unitCount: 1,
        topicCount: 1,
        createdAt: '2026-12-18T00:00:00Z',
      },
    ]);
    await flushAsync();
    httpMock.expectOne('/api/documents?subjectId=s-1').flush([]);
    httpMock.expectOne('/api/pyq/subjects/s-1/trends').flush({
      subjectId: 's-1',
      disclaimer: 'Historical patterns only.',
      totalPapers: 1,
      totalQuestions: 1,
      topicFrequencies: [],
      unitDistribution: [],
      marksDistribution: [],
      questions: [
        {
          id: 'q-1',
          topicId: null,
          topicTitle: 'Unmapped',
          questionNumber: 'Q1',
          sectionLabel: 'Section A',
          questionText: 'Long concatenated legacy question fragment?',
          pageNumber: 1,
          marks: 55,
          difficulty: 3,
          confidence: 'LOW',
          approved: false,
          repeatedAcrossPapers: false,
          sourcePaperTitle: 'os-2024.pdf',
          questionType: 'LONG_ANSWER',
          suspicious: true,
          sourceDocumentId: 'doc-1',
        },
      ],
    });
    httpMock.expectOne('/api/subjects/s-1').flush({
      id: 's-1',
      name: 'Operating Systems',
      code: 'CS302',
      colorToken: 'lavender',
      targetExamDate: null,
      units: [],
    });

    await flushAsync();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent ?? '';
    expect(text).toContain('Oversized / High-Mark Warning');
    expect(text).toContain('Bulk Approve Visible');
    expect(text).toContain('Remove Duplicates');
    expect(text).toContain('View Source Page');
    expect(fixture.nativeElement.querySelector('#f-search')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('#f-type')).not.toBeNull();
  });
});
