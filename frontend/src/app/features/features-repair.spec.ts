import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthStore } from '../core/auth/auth.store';
import { ProfileComponent } from './account/profile.component';
import { CoderArenaComponent } from './coder/coder-arena.component';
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
        CoderArenaComponent,
        ProfileComponent,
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

  it('Coder Arena shows clear JDoodle configuration guidance when credentials are absent', async () => {
    const fixture = TestBed.createComponent(CoderArenaComponent);
    fixture.detectChanges();

    httpMock.expectOne('/api/coder-arena/runtimes').flush({
      languages: [{ key: 'java', label: 'Java 21 (JDK)', monacoLanguage: 'java' }],
      remainingDailyQuota: 30,
      jdoodleConfigured: false,
    });
    httpMock.expectOne('/api/subjects').flush([
      {
        id: 's-1',
        name: 'DSA',
        code: 'CS201',
        colorToken: 'lavender',
        targetExamDate: null,
        unitCount: 1,
        topicCount: 1,
        createdAt: '2026-12-18T00:00:00Z',
      },
    ]);
    httpMock.expectOne('/api/coder-arena/submissions').flush([]);

    await flushAsync();
    httpMock.expectOne('/api/coder-arena/challenges?subjectId=s-1').flush([]);

    await flushAsync();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent ?? '';
    expect(text).toContain('JDOODLE_CLIENT_ID');
    expect(text).toContain('JDOODLE_CLIENT_SECRET');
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
});
