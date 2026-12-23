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

interface CriterionScore {
  criterion: string;
  awardedMarks: number;
  maxMarks: number;
  feedback: string;
}

interface EvaluationResult {
  evaluationId: string;
  scoreOutOf10: number;
  awardedMarks: number;
  maxMarks: number;
  percentage: number;
  criteriaBreakdown: CriterionScore[];
  pointsCovered: string[];
  missingPoints: string[];
  incorrectConcepts: string[];
  suggestedImprovement: string;
  modelAnswer: string;
  sourceSufficient: boolean;
  sourceReferences: string[];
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
        eyebrow="Criterion-Based Assessment"
        title="AI Examiner"
        subtitle="Submit your written exam answer with marks and an optional rubric for transparent, source-grounded grading."
      />

      @if (loading()) {
        <sb-loading-state label="Loading AI Examiner..." />
      } @else if (subjects().length === 0) {
        <sb-empty-state
          title="Create a subject first"
          description="Add a subject and syllabus topics so AI Examiner evaluations can ground feedback and update your topic mastery."
          character="manii"
          pose="explaining"
          expression="warm"
          actionLabel="Create Subject"
          (action)="go('/subjects')"
        />
      } @else {
        <div class="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
          <sb-study-card class="lg:col-span-6" variant="soft" title="Submit Written Answer" subtitle="Evaluated against your rubric, marks allocation & uploaded notes">
            @if (errorMessage()) {
              <div
                class="mb-4 rounded-xl border px-3.5 py-2.5 text-sm"
                style="background-color: var(--sb-error-bg); border-color: var(--sb-error-border); color: var(--sb-error-text);"
                role="alert"
              >
                {{ errorMessage() }}
              </div>
            }

            <form [formGroup]="form" (ngSubmit)="evaluate()" class="space-y-4">
              <div class="grid grid-cols-1 sm:grid-cols-3 gap-3">
                <div>
                  <label for="ex-subj" class="block text-xs font-medium mb-1">Subject</label>
                  <select
                    id="ex-subj"
                    formControlName="subjectId"
                    (change)="onSubjectChange()"
                    class="sb-input"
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
                    class="sb-input"
                  >
                    <option value="">General subject</option>
                    @for (t of topics(); track t.id) {
                      <option [value]="t.id">{{ t.title }}</option>
                    }
                  </select>
                </div>
                <div>
                  <label for="ex-marks" class="block text-xs font-medium mb-1">Marks</label>
                  <input
                    id="ex-marks"
                    type="number"
                    min="1"
                    max="100"
                    formControlName="maxMarks"
                    class="sb-input"
                  />
                </div>
              </div>

              <div>
                <label for="ex-q" class="block text-xs font-medium mb-1">Exam Question</label>
                <textarea
                  id="ex-q"
                  rows="2"
                  formControlName="questionText"
                  placeholder="e.g., Explain optimal substructure and overlapping subproblems with an example."
                  class="sb-input"
                ></textarea>
              </div>

              <div>
                <label for="ex-ans" class="block text-xs font-medium mb-1">Your Written Answer</label>
                <textarea
                  id="ex-ans"
                  rows="6"
                  formControlName="studentAnswer"
                  placeholder="Write your full exam-style answer..."
                  class="sb-input"
                ></textarea>
              </div>

              <div>
                <label for="ex-rubric" class="block text-xs font-medium mb-1">Marking Rubric (optional)</label>
                <input
                  id="ex-rubric"
                  type="text"
                  formControlName="rubricText"
                  placeholder="e.g., Definition (3), Recurrence (4), Complexity (3)"
                  class="sb-input"
                />
              </div>

              <sb-primary-button type="submit" [fullWidth]="true" [loading]="evaluating()">
                Evaluate Answer
              </sb-primary-button>
            </form>
          </sb-study-card>

          <div class="lg:col-span-6 space-y-5">
            @if (latestResult(); as res) {
              @if (res.aiSource === 'UNCONFIGURED') {
                <div
                  class="rounded-2xl border p-5 space-y-3 text-sm"
                  style="background-color: var(--sb-warning-bg); border-color: var(--sb-warning-border); color: var(--sb-warning-text);"
                  role="status"
                >
                  <p class="m-0 font-semibold">Live AI Grading Unavailable (Not Scored)</p>
                  <p class="m-0 text-xs leading-relaxed">{{ res.suggestedImprovement }}</p>
                  @if (res.criteriaBreakdown.length > 0) {
                    <div class="pt-2 border-t space-y-1.5" style="border-color: var(--sb-warning-border);">
                      <p class="m-0 text-xs font-semibold">Prepared {{ res.maxMarks }}-mark Rubric Structure:</p>
                      @for (c of res.criteriaBreakdown; track c.criterion) {
                        <div class="flex items-center justify-between text-xs">
                          <span>{{ c.criterion }}</span>
                          <span class="font-semibold">{{ c.maxMarks }} marks</span>
                        </div>
                      }
                    </div>
                  }
                </div>
              } @else {
                <sb-study-card
                  [title]="res.awardedMarks + ' / ' + res.maxMarks + ' Marks (' + res.percentage + '%)'"
                  [subtitle]="'Evaluated via ' + res.aiSource + (res.sourceSufficient ? ' · Grounded in your notes' : ' · General university standard (insufficient matching notes)')"
                >
                  <div class="space-y-4 text-sm">
                    <div class="w-full h-2.5 rounded-full overflow-hidden" style="background-color: var(--sb-lavender);">
                      <div
                        class="h-full rounded-full transition-all duration-300"
                        [style.width.%]="res.percentage"
                        [style.background-color]="res.percentage >= 80 ? '#3E9668' : (res.percentage >= 55 ? 'var(--sb-primary)' : 'var(--sb-coral)')"
                      ></div>
                    </div>

                    @if (res.updatedMasteryScore > 0) {
                      <div class="flex items-center justify-between">
                        <span class="sb-label">Updated Topic Mastery</span>
                        <sb-mastery-badge [score]="res.updatedMasteryScore" />
                      </div>
                    }

                    @if (res.criteriaBreakdown.length > 0) {
                      <div class="space-y-2 pt-1">
                        <p class="font-semibold m-0 text-xs uppercase tracking-wide" style="color: var(--sb-muted);">Criterion Breakdown</p>
                        <ul class="list-none m-0 p-0 divide-y" style="border-color: var(--sb-border);">
                          @for (c of res.criteriaBreakdown; track c.criterion) {
                            <li class="py-2 space-y-0.5">
                              <div class="flex items-center justify-between text-xs font-semibold">
                                <span>{{ c.criterion }}</span>
                                <span style="color: var(--sb-primary);">{{ c.awardedMarks }} / {{ c.maxMarks }}</span>
                              </div>
                              @if (c.feedback) {
                                <p class="m-0 text-xs" style="color: var(--sb-muted);">{{ c.feedback }}</p>
                              }
                            </li>
                          }
                        </ul>
                      </div>
                    }

                    @if (res.sourceReferences.length > 0) {
                      <div class="flex flex-wrap gap-1.5">
                        @for (ref of res.sourceReferences; track ref) {
                          <span class="px-2 py-0.5 rounded-full text-[11px] border" style="background-color: var(--sb-lavender); border-color: var(--sb-border); color: var(--sb-primary-hover);">
                            {{ ref }}
                          </span>
                        }
                      </div>
                    }

                    @if (res.pointsCovered.length > 0) {
                      <div>
                        <p class="font-semibold m-0 mb-1" style="color: var(--sb-success-text);">Points Covered</p>
                        <ul class="m-0 pl-5 space-y-1 text-xs">
                          @for (p of res.pointsCovered; track $index) { <li>{{ p }}</li> }
                        </ul>
                      </div>
                    }

                    @if (res.missingPoints.length > 0) {
                      <div>
                        <p class="font-semibold m-0 mb-1" style="color: var(--sb-warning-text);">Missing Concepts</p>
                        <ul class="m-0 pl-5 space-y-1 text-xs">
                          @for (p of res.missingPoints; track $index) { <li>{{ p }}</li> }
                        </ul>
                      </div>
                    }

                    @if (res.incorrectConcepts.length > 0) {
                      <div>
                        <p class="font-semibold m-0 mb-1" style="color: var(--sb-error-text);">Incorrect Statements</p>
                        <ul class="m-0 pl-5 space-y-1 text-xs">
                          @for (p of res.incorrectConcepts; track $index) { <li>{{ p }}</li> }
                        </ul>
                      </div>
                    }

                    <div>
                      <p class="font-semibold m-0 mb-1 text-xs">Suggested Improvement</p>
                      <p class="m-0 text-xs leading-relaxed" style="color: var(--sb-muted);">{{ res.suggestedImprovement }}</p>
                    </div>

                    @if (res.modelAnswer) {
                      <div class="p-3.5 rounded-xl border text-xs leading-relaxed" style="background-color: var(--sb-background); border-color: var(--sb-border);">
                        <p class="font-semibold m-0 mb-1">Model Answer</p>
                        <p class="m-0 whitespace-pre-line">{{ res.modelAnswer }}</p>
                      </div>
                    }
                  </div>
                </sb-study-card>
              }
            }

            @if (history().length > 0) {
              <sb-study-card variant="flat" title="Recent Evaluations" subtitle="Saved attempt history">
                <ul class="list-none m-0 p-0 divide-y" style="border-color: var(--sb-border);">
                  @for (h of history().slice(0, 6); track h.evaluationId) {
                    <li class="py-2.5 flex items-center justify-between gap-3 text-sm">
                      <span class="truncate text-xs">{{ h.suggestedImprovement || 'Evaluated response' }}</span>
                      <span class="text-xs font-semibold shrink-0">
                        {{ h.aiSource === 'UNCONFIGURED' ? 'Ungraded' : (h.awardedMarks + '/' + h.maxMarks + ' (' + h.percentage + '%)') }}
                      </span>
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
    maxMarks: [10, [Validators.required, Validators.min(1), Validators.max(100)]],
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
          maxMarks: raw.maxMarks,
          questionText: raw.questionText,
          studentAnswer: raw.studentAnswer,
          rubricText: raw.rubricText || null,
        })
      );
      this.latestResult.set(res);
      this.history.update((h) => [res, ...h]);
      if (res.aiSource !== 'UNCONFIGURED') {
        await this.auth.restoreSession();
      }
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
