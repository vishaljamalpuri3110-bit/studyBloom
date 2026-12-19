import { HttpClient } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AuthStore } from '../../core/auth/auth.store';
import { extractApiErrorMessage } from '../../core/http/api.interceptor';
import {
  AppShellComponent,
  EmptyStateComponent,
  LoadingStateComponent,
  MasteryBadgeComponent,
  PageHeaderComponent,
  PrimaryButtonComponent,
  StudyCardComponent,
} from '../../shared/ui';
import { CurriculumService, SubjectSummary, TopicItem } from '../curriculum/curriculum.service';

interface EvaluationResult {
  evaluationId: string;
  scoreOutOf10: number;
  pointsCovered: string[];
  missingPoints: string[];
  incorrectConcepts: string[];
  suggestedImprovement: string;
  modelAnswer: string;
  aiSource: string;
  updatedMasteryScore: number;
  createdAt: string;
}

@Component({
  selector: 'app-ai-examiner',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    AppShellComponent,
    PageHeaderComponent,
    StudyCardComponent,
    PrimaryButtonComponent,
    MasteryBadgeComponent,
    EmptyStateComponent,
    LoadingStateComponent,
  ],
  template: `
    <sb-app-shell
      pageTitle="AI Examiner"
      [displayName]="auth.user()?.displayName || 'Student'"
      [examGoal]="auth.user()?.examGoal || ''"
      [xp]="auth.user()?.xp ?? 0"
      [streak]="auth.user()?.currentStreak ?? 0"
      (logoutRequested)="auth.logout()"
    >
      <sb-page-header
        eyebrow="Descriptive Assessment"
        title="AI Examiner"
        subtitle="Submit your written exam answer with an optional rubric for structured point-by-point feedback."
      />

      @if (loading()) {
        <sb-loading-state label="Loading AI Examiner..." />
      } @else if (subjects().length === 0) {
        <sb-empty-state
          title="Create a subject first"
          description="Add a subject and syllabus topics so AI Examiner evaluations can update your topic mastery."
          character="manii"
          pose="explaining"
          expression="warm"
          actionLabel="Create Subject"
          (action)="go('/subjects')"
        />
      } @else {
        <div class="grid grid-cols-1 lg:grid-cols-2 gap-6">
          <sb-study-card title="Submit Written Answer" subtitle="Grounded in your syllabus & notes">
            @if (errorMessage()) {
              <div
                class="mb-4 rounded-xl border px-3.5 py-2.5 text-sm"
                style="background-color: var(--sb-error-bg); border-color: var(--sb-error-border); color: var(--sb-error-text);"
              >
                {{ errorMessage() }}
              </div>
            }

            <form [formGroup]="form" (ngSubmit)="evaluate()" class="space-y-4">
              <div class="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div>
                  <label for="ex-subj" class="block text-xs font-medium mb-1">Subject</label>
                  <select
                    id="ex-subj"
                    formControlName="subjectId"
                    (change)="onSubjectChange()"
                    class="w-full px-3 py-2 rounded-xl border text-sm"
                    style="background-color: var(--sb-surface); border-color: var(--sb-border);"
                  >
                    @for (s of subjects(); track s.id) {
                      <option [value]="s.id">{{ s.name }}</option>
                    }
                  </select>
                </div>
                <div>
                  <label for="ex-topic" class="block text-xs font-medium mb-1">Topic (optional)</label>
                  <select
                    id="ex-topic"
                    formControlName="topicId"
                    class="w-full px-3 py-2 rounded-xl border text-sm"
                    style="background-color: var(--sb-surface); border-color: var(--sb-border);"
                  >
                    <option value="">General subject</option>
                    @for (t of topics(); track t.id) {
                      <option [value]="t.id">{{ t.title }}</option>
                    }
                  </select>
                </div>
              </div>

              <div>
                <label for="ex-q" class="block text-xs font-medium mb-1">Exam Question</label>
                <textarea
                  id="ex-q"
                  rows="2"
                  formControlName="questionText"
                  placeholder="e.g., Explain optimal substructure and overlapping subproblems with an example."
                  class="w-full px-3 py-2 rounded-xl border text-sm"
                  style="border-color: var(--sb-border);"
                ></textarea>
              </div>

              <div>
                <label for="ex-ans" class="block text-xs font-medium mb-1">Your Written Answer</label>
                <textarea
                  id="ex-ans"
                  rows="5"
                  formControlName="studentAnswer"
                  placeholder="Write your full exam-style answer..."
                  class="w-full px-3 py-2 rounded-xl border text-sm"
                  style="border-color: var(--sb-border);"
                ></textarea>
              </div>

              <div>
                <label for="ex-rubric" class="block text-xs font-medium mb-1">Marking Rubric (optional)</label>
                <input
                  id="ex-rubric"
                  type="text"
                  formControlName="rubricText"
                  placeholder="e.g., Definition (3), Recurrence (4), Time Complexity (3)"
                  class="w-full px-3 py-2 rounded-xl border text-sm"
                  style="border-color: var(--sb-border);"
                />
              </div>

              <sb-primary-button type="submit" [fullWidth]="true" [loading]="evaluating()">
                Evaluate Answer
              </sb-primary-button>
            </form>
          </sb-study-card>

          <div class="space-y-5">
            @if (latestResult(); as res) {
              <sb-study-card [title]="'Score: ' + res.scoreOutOf10 + ' / 10'" [subtitle]="'Evaluated via ' + res.aiSource">
                <div class="space-y-4 text-sm">
                  @if (res.updatedMasteryScore > 0) {
                    <div class="flex items-center justify-between">
                      <span class="sb-label">Updated Topic Mastery</span>
                      <sb-mastery-badge [score]="res.updatedMasteryScore" />
                    </div>
                  }

                  @if (res.pointsCovered.length > 0) {
                    <div>
                      <p class="font-semibold m-0 mb-1" style="color: var(--sb-success-text);">Points Covered</p>
                      <ul class="m-0 pl-5 space-y-1">
                        @for (p of res.pointsCovered; track $index) { <li>{{ p }}</li> }
                      </ul>
                    </div>
                  }

                  @if (res.missingPoints.length > 0) {
                    <div>
                      <p class="font-semibold m-0 mb-1" style="color: var(--sb-warning-text);">Missing Points</p>
                      <ul class="m-0 pl-5 space-y-1">
                        @for (p of res.missingPoints; track $index) { <li>{{ p }}</li> }
                      </ul>
                    </div>
                  }

                  @if (res.incorrectConcepts.length > 0) {
                    <div>
                      <p class="font-semibold m-0 mb-1" style="color: var(--sb-error-text);">Concepts to Correct</p>
                      <ul class="m-0 pl-5 space-y-1">
                        @for (p of res.incorrectConcepts; track $index) { <li>{{ p }}</li> }
                      </ul>
                    </div>
                  }

                  <div>
                    <p class="font-semibold m-0 mb-1">Suggested Improvement</p>
                    <p class="m-0" style="color: var(--sb-muted);">{{ res.suggestedImprovement }}</p>
                  </div>

                  @if (res.modelAnswer) {
                    <div class="p-3.5 rounded-xl border" style="background-color: var(--sb-background); border-color: var(--sb-border);">
                      <p class="font-semibold m-0 mb-1">Model Answer</p>
                      <p class="m-0 whitespace-pre-line">{{ res.modelAnswer }}</p>
                    </div>
                  }
                </div>
              </sb-study-card>
            }

            @if (history().length > 0) {
              <sb-study-card title="Recent Evaluations" subtitle="Previous descriptive submissions">
                <ul class="list-none m-0 p-0 divide-y" style="border-color: var(--sb-border);">
                  @for (h of history().slice(0, 5); track h.evaluationId) {
                    <li class="py-2.5 flex items-center justify-between gap-3 text-sm">
                      <span class="truncate">{{ h.suggestedImprovement || 'Evaluated response' }}</span>
                      <span class="font-semibold shrink-0">{{ h.scoreOutOf10 }}/10</span>
                    </li>
                  }
                </ul>
              </sb-study-card>
            }
          </div>
        </div>
      }
    </sb-app-shell>
  `,
})
export class AiExaminerComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly curriculum = inject(CurriculumService);
  protected readonly auth = inject(AuthStore);

  protected readonly loading = signal(true);
  protected readonly evaluating = signal(false);
  protected readonly errorMessage = signal('');
  protected readonly subjects = signal<SubjectSummary[]>([]);
  protected readonly topics = signal<TopicItem[]>([]);
  protected readonly latestResult = signal<EvaluationResult | null>(null);
  protected readonly history = signal<EvaluationResult[]>([]);

  protected readonly form = this.fb.nonNullable.group({
    subjectId: ['', [Validators.required]],
    topicId: [''],
    questionText: ['', [Validators.required, Validators.maxLength(4000)]],
    studentAnswer: ['', [Validators.required, Validators.maxLength(12000)]],
    rubricText: ['', [Validators.maxLength(4000)]],
  });

  async ngOnInit(): Promise<void> {
    try {
      const [subjs, hist] = await Promise.all([
        this.curriculum.listSubjects(),
        firstValueFrom(this.http.get<EvaluationResult[]>('/api/examiner/history')),
      ]);
      this.subjects.set(subjs);
      this.history.set(hist);
      if (subjs.length > 0) {
        this.form.patchValue({ subjectId: subjs[0].id });
        await this.onSubjectChange();
      }
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.loading.set(false);
    }
  }

  async onSubjectChange(): Promise<void> {
    const subjId = this.form.controls.subjectId.value;
    if (!subjId) return;
    const detail = await this.curriculum.getSubject(subjId);
    this.topics.set(detail.units.flatMap((u) => u.topics));
  }

  async evaluate(): Promise<void> {
    this.form.markAllAsTouched();
    if (this.form.invalid) return;

    this.evaluating.set(true);
    this.errorMessage.set('');
    try {
      await this.auth.ensureCsrfCookie();
      const raw = this.form.getRawValue();
      const res = await firstValueFrom(
        this.http.post<EvaluationResult>('/api/examiner/evaluate', {
          subjectId: raw.subjectId,
          topicId: raw.topicId || null,
          questionText: raw.questionText,
          studentAnswer: raw.studentAnswer,
          rubricText: raw.rubricText || null,
        })
      );
      this.latestResult.set(res);
      this.history.update((h) => [res, ...h]);
      await this.auth.restoreSession();
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.evaluating.set(false);
    }
  }

  protected go(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
