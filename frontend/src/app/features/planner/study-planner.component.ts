import { HttpClient } from '@angular/common/http';
import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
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
  SecondaryButtonComponent,
  StudyCardComponent,
} from '../../shared/ui';
import {
  CurriculumService,
  EditableUnitDraft,
  SubjectSummary,
  SyllabusDraftResponse,
} from '../curriculum/curriculum.service';

interface PlanItem {
  id: string;
  topicId: string;
  topicTitle: string;
  subjectName: string;
  scheduledDate: string;
  priorityScore: number;
  plannedMinutes: number;
  completed: boolean;
  currentMastery: number;
}

interface StudyPlanResponse {
  planId: string | null;
  subjectId: string;
  subjectName: string;
  examDate: string | null;
  daysRemaining: number;
  warRoomActive: boolean;
  dailyBudgetMinutes?: number;
  totalPlannedMinutes?: number;
  overloadedDaysCount?: number;
  scheduleWarning?: string | null;
  items: PlanItem[];
}

interface SelectableTopic {
  unitIdx: number;
  topicIdx: number;
  unitTitle: string;
  title: string;
  estimatedMinutes: number;
  difficultyLevel: number;
  included: boolean;
}

@Component({
  selector: 'app-study-planner',
  standalone: true,
  imports: [
    FormsModule,
    AppShellComponent,
    PageHeaderComponent,
    StudyCardComponent,
    PrimaryButtonComponent,
    SecondaryButtonComponent,
    MasteryBadgeComponent,
    EmptyStateComponent,
    LoadingStateComponent,
  ],
  template: `
    <sb-app-shell
      pageTitle="Study Planner"
      [displayName]="auth.user()?.displayName || 'Student'"
      [examGoal]="auth.user()?.examGoal || ''"
      [xp]="auth.user()?.xp ?? 0"
      [streak]="auth.user()?.currentStreak ?? 0"
      (logoutRequested)="auth.logout()"
    >
      <sb-page-header
        title="Study Planner"
        subtitle="A calm daily schedule built around your exam date, available hours, and topics that need more focus."
      >
        <div actions class="flex flex-wrap gap-2">
          <sb-secondary-button size="sm" tone="neutral" [loading]="rescheduling()" (clicked)="rescheduleMissed()">
            Move Missed to Today
          </sb-secondary-button>
          @if (plan()?.warRoomActive) {
            <sb-primary-button size="sm" (clicked)="go('/war-room')">
              Open Exam War-Room
            </sb-primary-button>
          }
        </div>
      </sb-page-header>

      @if (loading()) {
        <sb-loading-state label="Loading your study schedule..." />
      } @else if (subjects().length === 0) {
        <sb-empty-state
          title="Create a subject first"
          description="Add a subject and approve its syllabus topics to build a personalized study plan."
          character="manii"
          pose="encouraging"
          expression="gentle"
          actionLabel="Create Subject"
          (action)="go('/subjects')"
        />
      } @else {
        <div class="space-y-6">
          @if (statusMessage()) {
            <div
              class="rounded-xl border px-4 py-2.5 text-sm"
              style="background-color: var(--sb-success-bg); border-color: var(--sb-success-border); color: var(--sb-success-text);"
              role="status"
            >
              {{ statusMessage() }}
            </div>
          }
          @if (errorMessage()) {
            <div
              class="rounded-xl border px-4 py-2.5 text-sm"
              style="background-color: var(--sb-error-bg); border-color: var(--sb-error-border); color: var(--sb-error-text);"
              role="alert"
            >
              {{ errorMessage() }}
            </div>
          }

          <!-- Complete Syllabus Approval Flow (when subject has no approved topics yet) -->
          @if (!hasApprovedTopics()) {
            <sb-study-card
              title="Step 1: Review & Approve Syllabus Topics"
              subtitle="Study Planner needs approved syllabus topics before building your daily schedule"
            >
              @if (latestDraft(); as draft) {
                <div class="space-y-4">
                  <p class="text-sm m-0" style="color: var(--sb-muted);">
                    Edit topic names, priority difficulty, or select which topics to include, then click <strong>Approve Syllabus</strong>.
                  </p>

                  <div class="space-y-2.5">
                    @for (row of draftTopicRows(); track $index) {
                      <div
                        class="grid grid-cols-1 sm:grid-cols-12 gap-2.5 items-center p-3 rounded-xl border"
                        style="background-color: var(--sb-background); border-color: var(--sb-border);"
                      >
                        <label class="sm:col-span-1 flex items-center justify-center cursor-pointer">
                          <input type="checkbox" [(ngModel)]="row.included" [attr.aria-label]="'Include ' + row.title" />
                        </label>
                        <div class="sm:col-span-6">
                          <input type="text" [(ngModel)]="row.title" class="sb-input" aria-label="Topic name" />
                        </div>
                        <div class="sm:col-span-3">
                          <select [(ngModel)]="row.difficultyLevel" class="sb-input" aria-label="Topic priority">
                            <option [ngValue]="1">Standard Priority</option>
                            <option [ngValue]="2">High Priority</option>
                            <option [ngValue]="3">Critical Priority</option>
                          </select>
                        </div>
                        <div class="sm:col-span-2">
                          <input type="number" min="15" max="240" [(ngModel)]="row.estimatedMinutes" class="sb-input" aria-label="Estimated minutes" />
                        </div>
                      </div>
                    }
                  </div>

                  <div class="flex flex-wrap items-center justify-between gap-3 pt-2">
                    <span class="text-xs" style="color: var(--sb-muted);">
                      {{ selectedDraftCount() }} topic(s) selected
                    </span>
                    <sb-primary-button
                      size="sm"
                      [loading]="approvingSyllabus()"
                      [disabled]="selectedDraftCount() === 0"
                      (clicked)="approveSyllabusFromPlanner(draft.id)"
                    >
                      Approve Syllabus
                    </sb-primary-button>
                  </div>
                </div>
              } @else {
                <div class="space-y-3">
                  <p class="text-sm m-0" style="color: var(--sb-muted);">
                    No syllabus draft exists for this subject yet. Upload and decompose your syllabus PDF first so Study Planner can schedule your topics.
                  </p>
                  <sb-primary-button size="sm" (clicked)="go('/syllabus?subjectId=' + selectedSubjectId())">
                    Upload &amp; Decompose Syllabus
                  </sb-primary-button>
                </div>
              }
            </sb-study-card>
          }

          <div class="grid grid-cols-1 lg:grid-cols-3 gap-6">
            <sb-study-card title="Generate Schedule" subtitle="Set exam date & generate daily tasks">
              <div class="space-y-3">
                <div>
                  <label for="pl-subj" class="block text-xs font-medium mb-1">Subject</label>
                  <select
                    id="pl-subj"
                    class="sb-input"
                    [ngModel]="selectedSubjectId()"
                    (ngModelChange)="onSubjectChange($event)"
                  >
                    @for (s of subjects(); track s.id) {
                      <option [value]="s.id">{{ s.name }}</option>
                    }
                  </select>
                </div>
                <div>
                  <label for="pl-date" class="block text-xs font-medium mb-1">Target exam date</label>
                  <input
                    id="pl-date"
                    type="date"
                    [(ngModel)]="examDate"
                    class="sb-input"
                  />
                </div>
                <div>
                  <label for="pl-minutes" class="block text-xs font-medium mb-1">Daily study budget (minutes)</label>
                  <input
                    id="pl-minutes"
                    type="number"
                    min="15"
                    max="600"
                    step="15"
                    [(ngModel)]="dailyStudyMinutes"
                    class="sb-input"
                  />
                </div>
                <p class="text-xs m-0" style="color: var(--sb-muted);">
                  @if (hasApprovedTopics()) {
                    Syllabus approved ({{ approvedTopicCount() }} topics · prioritizes weakness, mistakes &amp; PYQ hits).
                  } @else {
                    Approve syllabus topics above to enable plan generation.
                  }
                </p>
                <sb-primary-button
                  size="sm"
                  [fullWidth]="true"
                  [disabled]="!hasApprovedTopics()"
                  [loading]="generating()"
                  (clicked)="generate()"
                >
                  Generate Priority Plan
                </sb-primary-button>
              </div>
            </sb-study-card>

            <sb-study-card variant="soft" title="Focus Study Timer" subtitle="Track deep study sessions" class="lg:col-span-2">
              <div class="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
                <div>
                  <p class="text-3xl font-semibold m-0">{{ formattedTimer() }}</p>
                  <p class="sb-label m-0 mt-1">Log your active focus block to earn XP and record study consistency.</p>
                </div>
                <div class="flex flex-wrap gap-2">
                  <sb-secondary-button size="sm" (clicked)="toggleTimer()">
                    {{ timerRunning() ? 'Pause' : 'Start Timer' }}
                  </sb-secondary-button>
                  <sb-primary-button size="sm" [loading]="loggingSession()" (clicked)="logSession()">
                    Log Session
                  </sb-primary-button>
                </div>
              </div>
            </sb-study-card>
          </div>

          @if (plan(); as p) {
            @if (p.scheduleWarning) {
              <div
                class="rounded-xl border px-4 py-3 text-sm"
                style="background-color: var(--sb-warning-bg); border-color: var(--sb-warning-border); color: var(--sb-warning-text);"
                role="status"
              >
                {{ p.scheduleWarning }}
              </div>
            }

            <sb-study-card
              variant="flat"
              [title]="p.subjectName + ' Schedule'"
              [subtitle]="(p.examDate ? 'Exam: ' + p.examDate + ' (' + p.daysRemaining + ' days)' : 'No exam date set') + (p.totalPlannedMinutes ? ' · ' + p.totalPlannedMinutes + 'm planned total · Daily target ' + (p.dailyBudgetMinutes ?? dailyStudyMinutes) + 'm' : '')"
            >
              @if (p.items.length === 0) {
                <p class="text-sm m-0" style="color: var(--sb-muted);">
                  {{ hasApprovedTopics()
                    ? 'No study plan generated for this subject yet. Click "Generate Priority Plan" above.'
                    : 'Approve your syllabus topics above first, then click "Generate Priority Plan".' }}
                </p>
              } @else {
                <div class="space-y-6">
                  @for (group of groupedPlanItems(); track group.date) {
                    <section>
                      <div class="flex flex-wrap items-center justify-between gap-2 pb-2 mb-1 border-b" style="border-color: var(--sb-border);">
                        <h4 class="m-0 text-sm font-semibold">{{ group.label }}</h4>
                        <span
                          class="text-xs font-medium"
                          [style.color]="group.totalMinutes > (p.dailyBudgetMinutes ?? dailyStudyMinutes) ? 'var(--sb-warning-text)' : 'var(--sb-muted)'"
                        >
                          {{ group.totalMinutes }} min planned
                        </span>
                      </div>
                      <ul class="list-none m-0 p-0 divide-y" style="border-color: var(--sb-border);">
                        @for (item of group.items; track item.id) {
                          <li class="py-3 flex flex-wrap items-center justify-between gap-3">
                            <label class="flex items-center gap-3 cursor-pointer min-w-0 flex-1">
                              <input
                                type="checkbox"
                                [checked]="item.completed"
                                (change)="toggleItem(item)"
                              />
                              <span class="min-w-0">
                                <span class="block text-sm font-semibold" [class.line-through]="item.completed">
                                  {{ item.topicTitle }}
                                </span>
                                <span class="sb-label block text-xs">
                                  {{ item.plannedMinutes }} min · Priority {{ item.priorityScore }}
                                </span>
                              </span>
                            </label>
                            <div class="flex items-center gap-2 shrink-0">
                              <sb-mastery-badge [score]="item.currentMastery" size="sm" />
                              <sb-secondary-button size="sm" tone="lavender" (clicked)="go('/learn/' + item.topicId)">
                                Study
                              </sb-secondary-button>
                            </div>
                          </li>
                        }
                      </ul>
                    </section>
                  }
                </div>
              }
            </sb-study-card>
          }
        </div>
      }
    </sb-app-shell>
  `,
})
export class StudyPlannerComponent implements OnInit, OnDestroy {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly curriculum = inject(CurriculumService);
  protected readonly auth = inject(AuthStore);

  protected readonly loading = signal(true);
  protected readonly generating = signal(false);
  protected readonly approvingSyllabus = signal(false);
  protected readonly rescheduling = signal(false);
  protected readonly loggingSession = signal(false);
  protected readonly statusMessage = signal('');
  protected readonly errorMessage = signal('');
  protected readonly subjects = signal<SubjectSummary[]>([]);
  protected readonly selectedSubjectId = signal('');
  protected readonly approvedTopicCount = signal(0);
  protected readonly latestDraft = signal<SyllabusDraftResponse | null>(null);
  protected readonly draftTopicRows = signal<SelectableTopic[]>([]);
  protected readonly plan = signal<StudyPlanResponse | null>(null);
  protected examDate = '';
  protected dailyStudyMinutes = 90;

  protected readonly hasApprovedTopics = computed(() => this.approvedTopicCount() > 0);
  protected readonly selectedDraftCount = computed(() =>
    this.draftTopicRows().filter((r) => r.included && r.title.trim().length > 0).length
  );

  protected readonly groupedPlanItems = computed(() => {
    const items = this.plan()?.items ?? [];
    const todayIso = new Date().toISOString().slice(0, 10);
    const map = new Map<string, PlanItem[]>();
    for (const it of items) {
      const list = map.get(it.scheduledDate) ?? [];
      list.push(it);
      map.set(it.scheduledDate, list);
    }
    return Array.from(map.entries()).map(([date, list]) => ({
      date,
      label: date === todayIso ? `Today (${date})` : date,
      totalMinutes: list.reduce((sum, i) => sum + i.plannedMinutes, 0),
      items: list,
    }));
  });

  protected readonly elapsedSeconds = signal(0);
  protected readonly timerRunning = signal(false);
  private timerHandle: ReturnType<typeof setInterval> | null = null;

  protected readonly formattedTimer = computed(() => {
    const s = this.elapsedSeconds();
    const mins = Math.floor(s / 60);
    const secs = s % 60;
    return `${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
  });

  async ngOnInit(): Promise<void> {
    this.dailyStudyMinutes = this.auth.user()?.dailyStudyMinutes ?? 90;
    try {
      const subjs = await this.curriculum.listSubjects();
      this.subjects.set(subjs);
      if (subjs.length > 0) {
        await this.onSubjectChange(subjs[0].id);
      }
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.loading.set(false);
    }
  }

  ngOnDestroy(): void {
    if (this.timerHandle) clearInterval(this.timerHandle);
  }

  async onSubjectChange(subjectId: string): Promise<void> {
    this.selectedSubjectId.set(subjectId);
    this.errorMessage.set('');
    const [res, detail, syllabi] = await Promise.all([
      firstValueFrom(this.http.get<StudyPlanResponse>(`/api/planner/subjects/${subjectId}`)),
      this.curriculum.getSubject(subjectId),
      this.curriculum.listSyllabi(subjectId),
    ]);
    this.plan.set(res);
    this.examDate = res.examDate ?? '';
    if (res.dailyBudgetMinutes) {
      this.dailyStudyMinutes = res.dailyBudgetMinutes;
    }
    const topicCount = detail.units.reduce((sum, u) => sum + u.topics.length, 0);
    this.approvedTopicCount.set(topicCount);

    const draft = syllabi[0] ?? null;
    this.latestDraft.set(draft);
    if (draft) {
      const rows: SelectableTopic[] = [];
      draft.units.forEach((u, uIdx) => {
        u.topics.forEach((t, tIdx) => {
          rows.push({
            unitIdx: uIdx,
            topicIdx: tIdx,
            unitTitle: u.title,
            title: t.title,
            estimatedMinutes: t.estimatedMinutes || 35,
            difficultyLevel: t.difficultyLevel || 2,
            included: true,
          });
        });
      });
      this.draftTopicRows.set(rows);
    } else {
      this.draftTopicRows.set([]);
    }
  }

  async approveSyllabusFromPlanner(syllabusId: string): Promise<void> {
    const draft = this.latestDraft();
    if (!draft) return;

    this.approvingSyllabus.set(true);
    this.errorMessage.set('');
    this.statusMessage.set('');
    try {
      const clonedUnits: EditableUnitDraft[] = structuredClone(draft.units);
      const rows = this.draftTopicRows();
      clonedUnits.forEach((u, uIdx) => {
        const unitRows = rows.filter((r) => r.unitIdx === uIdx);
        u.topics = u.topics
          .map((t, tIdx) => {
            const match = unitRows.find((r) => r.topicIdx === tIdx);
            if (!match || !match.included || !match.title.trim()) return null;
            return {
              ...t,
              title: match.title.trim(),
              estimatedMinutes: Math.max(15, Math.min(240, match.estimatedMinutes || 35)),
              difficultyLevel: Math.max(1, Math.min(3, match.difficultyLevel || 2)),
            };
          })
          .filter((item): item is NonNullable<typeof item> => item !== null);
      });
      const nonEmptyUnits = clonedUnits.filter((u) => u.topics.length > 0);
      if (nonEmptyUnits.length === 0) {
        this.errorMessage.set('Select at least one topic before approving.');
        return;
      }

      await this.curriculum.updateDraft(syllabusId, nonEmptyUnits);
      await this.curriculum.approveSyllabus(syllabusId);
      await this.onSubjectChange(this.selectedSubjectId());
      this.statusMessage.set('Syllabus approved! You can now generate your priority study plan.');
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.approvingSyllabus.set(false);
    }
  }

  async generate(): Promise<void> {
    const subjId = this.selectedSubjectId();
    if (!subjId || !this.hasApprovedTopics()) return;
    this.generating.set(true);
    this.errorMessage.set('');
    try {
      await this.auth.ensureCsrfCookie();
      const res = await firstValueFrom(
        this.http.post<StudyPlanResponse>(`/api/planner/subjects/${subjId}/generate`, {
          examDate: this.examDate || null,
          dailyStudyMinutes: this.dailyStudyMinutes,
        })
      );
      this.plan.set(res);
      await this.auth.restoreSession();
      this.statusMessage.set('Priority study plan generated from your approved topics, mistakes, and mastery.');
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.generating.set(false);
    }
  }

  async toggleItem(item: PlanItem): Promise<void> {
    try {
      await this.auth.ensureCsrfCookie();
      await firstValueFrom(
        this.http.patch(`/api/planner/items/${item.id}`, { completed: !item.completed })
      );
      await this.onSubjectChange(this.selectedSubjectId());
      await this.auth.restoreSession();
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    }
  }

  async rescheduleMissed(): Promise<void> {
    this.rescheduling.set(true);
    try {
      await this.auth.ensureCsrfCookie();
      const res = await firstValueFrom(
        this.http.post<{ rescheduledCount: number }>('/api/planner/reschedule-missed', {})
      );
      this.statusMessage.set(`Moved ${res.rescheduledCount} missed task(s) to today.`);
      if (this.selectedSubjectId()) {
        await this.onSubjectChange(this.selectedSubjectId());
      }
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.rescheduling.set(false);
    }
  }

  protected toggleTimer(): void {
    if (this.timerRunning()) {
      if (this.timerHandle) clearInterval(this.timerHandle);
      this.timerHandle = null;
      this.timerRunning.set(false);
    } else {
      this.timerRunning.set(true);
      this.timerHandle = setInterval(() => this.elapsedSeconds.update((s) => s + 1), 1000);
    }
  }

  async logSession(): Promise<void> {
    const subjId = this.selectedSubjectId();
    if (!subjId) return;
    const mins = Math.max(1, Math.round(this.elapsedSeconds() / 60) || 25);
    this.loggingSession.set(true);
    try {
      await this.auth.ensureCsrfCookie();
      await firstValueFrom(
        this.http.post('/api/planner/sessions', {
          subjectId: subjId,
          durationMinutes: mins,
          label: `Focused study block (${mins}m)`,
        })
      );
      if (this.timerHandle) clearInterval(this.timerHandle);
      this.timerHandle = null;
      this.timerRunning.set(false);
      this.elapsedSeconds.set(0);
      this.statusMessage.set(`Logged ${mins}-minute study session.`);
      await this.auth.restoreSession();
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.loggingSession.set(false);
    }
  }

  protected go(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
