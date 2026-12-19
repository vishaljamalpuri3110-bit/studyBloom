import { Component, HostListener, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthStore } from '../../core/auth/auth.store';
import { extractApiErrorMessage } from '../../core/http/api.interceptor';
import {
  AppShellComponent,
  LoadingStateComponent,
  MascotMessageComponent,
  MasteryBadgeComponent,
  PageHeaderComponent,
  PrimaryButtonComponent,
  SecondaryButtonComponent,
  StudyCardComponent,
} from '../../shared/ui';
import {
  LearningApiService,
  QuizStartResponse,
  QuizSubmitResponse,
} from './learning-api.service';

@Component({
  selector: 'app-practice-quiz',
  standalone: true,
  imports: [
    AppShellComponent,
    PageHeaderComponent,
    StudyCardComponent,
    PrimaryButtonComponent,
    SecondaryButtonComponent,
    MasteryBadgeComponent,
    MascotMessageComponent,
    LoadingStateComponent,
  ],
  template: `
    <sb-app-shell
      [pageTitle]="examMode() ? 'Exam Simulation' : 'Adaptive Practice'"
      [displayName]="auth.user()?.displayName || 'Student'"
      [examGoal]="auth.user()?.examGoal || ''"
      [xp]="auth.user()?.xp ?? 0"
      [streak]="auth.user()?.currentStreak ?? 0"
      (logoutRequested)="auth.logout()"
    >
      <sb-page-header
        [eyebrow]="examMode() ? 'Timed Assessment · Autosave Active' : 'Adaptive Difficulty Practice'"
        [title]="examMode() ? 'Subject Exam Simulation' : 'Topic Practice Quiz'"
        [subtitle]="examMode() ? 'Full-screen simulation with countdown and visibility-change notices. Browser tab switching cannot be completely prevented.' : '3 consecutive correct answers raise difficulty; 2 wrong answers lower difficulty and check prerequisites.'"
      >
        <div actions class="flex flex-wrap items-center gap-2.5">
          @if (quiz() && !result()) {
            <span
              class="px-3 py-1 rounded-full text-xs font-semibold border"
              style="background-color: var(--sb-surface); border-color: var(--sb-border);"
            >
              Time: {{ formattedTime() }}
            </span>
          }
          <sb-secondary-button size="sm" tone="neutral" (clicked)="goBack()">
            Back
          </sb-secondary-button>
        </div>
      </sb-page-header>

      @if (loading()) {
        <sb-loading-state label="Generating practice questions..." />
      } @else if (errorMessage()) {
        <sb-study-card title="Could not start quiz">
          <p class="text-sm m-0 mb-4" style="color: var(--sb-error-text);">{{ errorMessage() }}</p>
          <sb-secondary-button size="sm" (clicked)="goBack()">Go Back</sb-secondary-button>
        </sb-study-card>
      } @else if (result(); as res) {
        <div class="space-y-6">
          <sb-mascot-message
            character="vishu"
            pose="celebrating"
            expression="sparkle"
            size="md"
            [message]="'You scored ' + res.score + ' / ' + res.total + '. Next adaptive difficulty level: ' + res.nextDifficulty + '.'"
          />

          <sb-study-card title="Assessment Summary" subtitle="Deterministic mastery & prerequisite check">
            <div class="flex flex-wrap items-center justify-between gap-4">
              <div>
                <p class="m-0 text-2xl font-semibold">{{ res.score }} / {{ res.total }} correct</p>
                <p class="sb-label m-0 mt-1">
                  Updated topic mastery: {{ res.updatedMasteryScore }}% · Next difficulty: Level {{ res.nextDifficulty }}
                  @if (res.visibilityWarnings > 0) {
                    · Tab-switch warnings: {{ res.visibilityWarnings }}
                  }
                </p>
              </div>
              <sb-mastery-badge [score]="res.updatedMasteryScore" />
            </div>

            @if (res.recommendPrerequisiteReview && res.weakPrerequisiteTitles.length > 0) {
              <div
                class="mt-4 rounded-xl border p-3.5 text-sm"
                style="background-color: var(--sb-warning-bg); border-color: var(--sb-warning-border); color: var(--sb-warning-text);"
              >
                Recommended prerequisite review: {{ res.weakPrerequisiteTitles.join(', ') }}
              </div>
            }

            <div class="mt-5 flex flex-wrap gap-2.5">
              <sb-primary-button size="sm" (clicked)="startQuiz(res.nextDifficulty)">
                Practice Again (Level {{ res.nextDifficulty }})
              </sb-primary-button>
              <sb-secondary-button size="sm" tone="neutral" (clicked)="goBack()">
                Return to Learning
              </sb-secondary-button>
            </div>
          </sb-study-card>

          <div class="space-y-3">
            @for (out of res.outcomes; track out.questionId; let idx = $index) {
              <sb-study-card [title]="'Q' + (idx + 1) + ': ' + out.prompt">
                <div class="space-y-1.5 text-sm">
                  <p class="m-0">
                    Your answer:
                    <strong [style.color]="out.correct ? 'var(--sb-success-text)' : 'var(--sb-error-text)'">
                      {{ out.selectedOption || 'Not answered' }}
                    </strong>
                  </p>
                  @if (!out.correct) {
                    <p class="m-0" style="color: var(--sb-success-text);">
                      Correct answer: <strong>{{ out.correctAnswer }}</strong>
                    </p>
                  }
                  @if (out.explanation) {
                    <p class="m-0 pt-1" style="color: var(--sb-muted);">{{ out.explanation }}</p>
                  }
                </div>
              </sb-study-card>
            }
          </div>
        </div>
      } @else if (quiz(); as qz) {
        <div class="space-y-5">
          @if (visibilityWarnings() > 0) {
            <div
              class="rounded-xl border px-4 py-2.5 text-xs"
              style="background-color: var(--sb-warning-bg); border-color: var(--sb-warning-border); color: var(--sb-warning-text);"
              role="alert"
            >
              Tab visibility change detected ({{ visibilityWarnings() }}). Stay on this tab during exam simulation.
            </div>
          }

          @for (q of qz.questions; track q.id; let idx = $index) {
            <sb-study-card [title]="'Question ' + (idx + 1) + ' (Level ' + q.difficulty + ')'">
              <p class="text-sm font-medium m-0 mb-3">{{ q.prompt }}</p>
              <div class="space-y-2">
                @for (opt of q.options; track opt) {
                  <label
                    class="flex items-center gap-3 p-3 rounded-xl border cursor-pointer text-sm transition-colors"
                    [style.background-color]="selectedAnswers()[q.id] === opt ? 'var(--sb-lavender)' : 'var(--sb-surface)'"
                    [style.border-color]="selectedAnswers()[q.id] === opt ? 'var(--sb-primary)' : 'var(--sb-border)'"
                  >
                    <input
                      type="radio"
                      [name]="'q_' + q.id"
                      [checked]="selectedAnswers()[q.id] === opt"
                      (change)="selectOption(q.id, opt)"
                    />
                    <span>{{ opt }}</span>
                  </label>
                }
              </div>
            </sb-study-card>
          }

          <div class="flex justify-end">
            <sb-primary-button [loading]="submitting()" (clicked)="submit()">
              Submit Answers
            </sb-primary-button>
          </div>
        </div>
      }
    </sb-app-shell>
  `,
})
export class PracticeQuizComponent implements OnInit, OnDestroy {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly api = inject(LearningApiService);
  protected readonly auth = inject(AuthStore);

  protected readonly loading = signal(true);
  protected readonly submitting = signal(false);
  protected readonly errorMessage = signal('');
  protected readonly quiz = signal<QuizStartResponse | null>(null);
  protected readonly result = signal<QuizSubmitResponse | null>(null);
  protected readonly selectedAnswers = signal<Record<string, string>>({});
  protected readonly visibilityWarnings = signal(0);
  protected readonly examMode = signal(false);
  protected readonly secondsLeft = signal(600);

  private targetId = '';
  private timerHandle: ReturnType<typeof setInterval> | null = null;
  private autosaveHandle: ReturnType<typeof setInterval> | null = null;

  protected readonly formattedTime = computed(() => {
    const s = Math.max(0, this.secondsLeft());
    const mins = Math.floor(s / 60);
    const secs = s % 60;
    return `${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
  });

  async ngOnInit(): Promise<void> {
    this.examMode.set(this.route.snapshot.queryParamMap.get('mode') === 'exam');
    this.targetId = this.route.snapshot.paramMap.get('topicId') ?? '';
    await this.startQuiz(0);
  }

  ngOnDestroy(): void {
    this.clearTimers();
  }

  @HostListener('document:visibilitychange')
  onVisibilityChange(): void {
    if (document.hidden && this.quiz() && !this.result()) {
      this.visibilityWarnings.update((v) => v + 1);
    }
  }

  async startQuiz(difficulty: number): Promise<void> {
    this.clearTimers();
    this.loading.set(true);
    this.errorMessage.set('');
    this.result.set(null);
    this.selectedAnswers.set({});
    this.visibilityWarnings.set(0);

    try {
      const started = this.examMode()
        ? await this.api.startExamSim(this.targetId)
        : await this.api.startTopicQuiz(this.targetId, difficulty);
      this.quiz.set(started);
      this.secondsLeft.set(this.examMode() ? 1200 : 480);

      this.timerHandle = setInterval(() => {
        if (this.secondsLeft() <= 1) {
          this.clearTimers();
          void this.submit();
        } else {
          this.secondsLeft.update((s) => s - 1);
        }
      }, 1000);

      this.autosaveHandle = setInterval(() => {
        const qz = this.quiz();
        if (qz && !this.result()) {
          void this.api.autosaveQuiz(qz.attemptId, this.buildAnswersPayload(), this.visibilityWarnings());
        }
      }, 15000);
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.loading.set(false);
    }
  }

  protected selectOption(questionId: string, option: string): void {
    this.selectedAnswers.update((curr) => ({ ...curr, [questionId]: option }));
  }

  async submit(): Promise<void> {
    const qz = this.quiz();
    if (!qz || this.submitting()) return;

    this.clearTimers();
    this.submitting.set(true);
    try {
      const res = await this.api.submitQuiz(qz.attemptId, this.buildAnswersPayload(), this.visibilityWarnings());
      this.result.set(res);
      await this.auth.restoreSession();
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.submitting.set(false);
    }
  }

  private buildAnswersPayload(): Array<{ questionId: string; selectedOption: string }> {
    const qz = this.quiz();
    if (!qz) return [];
    const map = this.selectedAnswers();
    return qz.questions.map((q) => ({
      questionId: q.id,
      selectedOption: map[q.id] ?? '',
    }));
  }

  private clearTimers(): void {
    if (this.timerHandle) clearInterval(this.timerHandle);
    if (this.autosaveHandle) clearInterval(this.autosaveHandle);
    this.timerHandle = null;
    this.autosaveHandle = null;
  }

  protected goBack(): void {
    if (this.examMode()) {
      void this.router.navigateByUrl('/subjects');
    } else {
      void this.router.navigateByUrl('/learn/' + this.targetId);
    }
  }
}
