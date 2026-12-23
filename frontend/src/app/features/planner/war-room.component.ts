import { HttpClient } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AuthStore } from '../../core/auth/auth.store';
import { extractApiErrorMessage } from '../../core/http/api.interceptor';
import {
  AppShellComponent,
  EmptyStateComponent,
  LoadingStateComponent,
  MarkdownViewComponent,
  MascotMessageComponent,
  MasteryBadgeComponent,
  MermaidViewerComponent,
  PageHeaderComponent,
  PrimaryButtonComponent,
  SecondaryButtonComponent,
  StudyCardComponent,
} from '../../shared/ui';
import { CurriculumService, SubjectSummary } from '../curriculum/curriculum.service';

interface WarRoomTopic {
  topicId: string;
  title: string;
  masteryScore: number;
  mistakeCount: number;
  attemptsCount: number;
  historicalPyqHits: number;
  estimatedMinutes: number;
  priorityScore: number;
}

interface WarRoomDefinition {
  topicId: string;
  topicTitle: string;
  summary: string;
}

interface WarRoomResponse {
  subjectId: string;
  subjectName: string;
  examDate: string | null;
  hoursRemainingEstimate: number;
  examWithin24Hours: boolean;
  disclaimer: string;
  totalTopicsCount: number;
  masteredTopicsCount: number;
  completedPlanItems: number;
  totalPlanItems: number;
  missingDataReasons: string[];
  redZoneTopics: WarRoomTopic[];
  highFrequencyPyqTopics: WarRoomTopic[];
  recentMistakes: string[];
  keyDefinitions?: WarRoomDefinition[];
  quickMermaidSyntax?: string | null;
  revisionSheetMarkdown: string;
}

@Component({
  selector: 'app-war-room',
  standalone: true,
  imports: [
    FormsModule,
    AppShellComponent,
    PageHeaderComponent,
    StudyCardComponent,
    PrimaryButtonComponent,
    SecondaryButtonComponent,
    MasteryBadgeComponent,
    MascotMessageComponent,
    EmptyStateComponent,
    LoadingStateComponent,
    MarkdownViewComponent,
    MermaidViewerComponent,
  ],
  template: `
    <sb-app-shell
      pageTitle="Exam War-Room"
      [displayName]="auth.user()?.displayName || 'Student'"
      [examGoal]="auth.user()?.examGoal || ''"
      [xp]="auth.user()?.xp ?? 0"
      [streak]="auth.user()?.currentStreak ?? 0"
      (logoutRequested)="auth.logout()"
    >
      <sb-page-header
        title="Exam War-Room"
        subtitle="Last-day priorities computed directly from your mastery scores, recent mistakes, syllabus topics, and past papers."
      >
        <div actions>
          <select
            aria-label="Select subject"
            class="sb-input"
            [ngModel]="selectedSubjectId()"
            (ngModelChange)="loadSubject($event)"
          >
            @for (s of subjects(); track s.id) {
              <option [value]="s.id">{{ s.name }}</option>
            }
          </select>
        </div>
      </sb-page-header>

      @if (loading()) {
        <sb-loading-state label="Preparing War-Room focus sheet..." />
      } @else if (subjects().length === 0) {
        <sb-empty-state
          title="No subjects yet"
          description="Create a subject and set an exam date to populate your War-Room focus view."
          character="vishu"
          pose="focused"
          expression="determined"
          actionLabel="Create Subject"
          (action)="go('/subjects')"
        />
      } @else if (warRoom(); as wr) {
        <div class="space-y-6">
          <sb-mascot-message
            character="vishu"
            pose="focused"
            expression="determined"
            size="md"
            [message]="wr.examWithin24Hours ? 'Exam is within 24 hours! Focus strictly on red-zone topics and rapid drills below.' : 'War-Room priorities for ' + wr.subjectName + '. Full <24h countdown mode highlights automatically before your exam date.'"
          />

          <!-- Readiness & Plan Progress Strip -->
          <div class="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <sb-study-card padding="sm">
              <p class="sb-label m-0 text-xs">Exam Countdown</p>
              <p class="m-0 mt-1 text-lg font-semibold">
                @if (wr.examDate) {
                  {{ wr.examWithin24Hours ? 'Less than 24h' : wr.hoursRemainingEstimate + 'h est.' }}
                } @else {
                  No exam date set
                }
              </p>
              <p class="sb-label m-0 text-xs">{{ wr.examDate || 'Set date in Study Planner' }}</p>
            </sb-study-card>

            <sb-study-card padding="sm">
              <p class="sb-label m-0 text-xs">Topic Readiness</p>
              <p class="m-0 mt-1 text-lg font-semibold">{{ readinessPercent() }}%</p>
              <p class="sb-label m-0 text-xs">{{ wr.masteredTopicsCount }} / {{ wr.totalTopicsCount }} topic(s) at Green (&ge;80%)</p>
            </sb-study-card>

            <sb-study-card padding="sm">
              <p class="sb-label m-0 text-xs">Study Plan Progress</p>
              <p class="m-0 mt-1 text-lg font-semibold">
                {{ wr.totalPlanItems > 0 ? wr.completedPlanItems + ' / ' + wr.totalPlanItems : 'No plan' }}
              </p>
              <p class="sb-label m-0 text-xs">Completed scheduled sessions</p>
            </sb-study-card>
          </div>

          <div
            class="rounded-xl border px-4 py-2.5 text-xs"
            style="background-color: var(--sb-info-bg); border-color: var(--sb-info-border); color: var(--sb-info-text);"
          >
            {{ wr.disclaimer }}
          </div>

          @if (wr.missingDataReasons.length > 0) {
            <sb-study-card title="Data Needed for Deeper War-Room Signals" subtitle="War-Room uses real activity only — complete these steps to enrich insights">
              <ul class="m-0 pl-5 space-y-1.5 text-sm" style="color: var(--sb-muted);">
                @for (reason of wr.missingDataReasons; track reason) {
                  <li>{{ reason }}</li>
                }
              </ul>
            </sb-study-card>
          }

          <div class="grid grid-cols-1 lg:grid-cols-2 gap-6">
            <sb-study-card title="Red-Zone Weak Topics (<60%)" subtitle="Ranked by weakness, mistakes & historical PYQ hits">
              @if (wr.redZoneTopics.length === 0) {
                <p class="text-sm m-0" style="color: var(--sb-muted);">
                  {{ wr.totalTopicsCount === 0
                    ? 'Approve a syllabus for this subject so red-zone topics can be tracked.'
                    : 'No red-zone topics remaining in this subject!' }}
                </p>
              } @else {
                <ul class="list-none m-0 p-0 divide-y" style="border-color: var(--sb-border);">
                  @for (t of wr.redZoneTopics; track t.topicId) {
                    <li class="py-2.5 flex items-center justify-between gap-3">
                      <div class="min-w-0">
                        <p class="m-0 text-sm font-semibold">{{ t.title }}</p>
                        <p class="sb-label m-0 text-xs">
                          {{ t.estimatedMinutes }}m · {{ t.mistakeCount }} mistake(s) · {{ t.historicalPyqHits }} PYQ hits
                        </p>
                      </div>
                      <div class="flex items-center gap-2 shrink-0">
                        <sb-mastery-badge [score]="t.masteryScore" size="sm" />
                        <sb-primary-button size="sm" (clicked)="go('/practice/' + t.topicId)">
                          Rapid Drill
                        </sb-primary-button>
                      </div>
                    </li>
                  }
                </ul>
              }
            </sb-study-card>

            <sb-study-card title="High-Frequency Historical PYQ Topics" subtitle="Extracted from your uploaded past papers">
              @if (wr.highFrequencyPyqTopics.length === 0) {
                <div class="space-y-3">
                  <p class="text-sm m-0" style="color: var(--sb-muted);">
                    No past-paper questions mapped for this subject yet. Upload a past paper in PYQ Analyzer to see recurring themes.
                  </p>
                  <sb-secondary-button size="sm" tone="lavender" (clicked)="go('/pyq-analyzer')">
                    Open PYQ Analyzer
                  </sb-secondary-button>
                </div>
              } @else {
                <ul class="list-none m-0 p-0 divide-y" style="border-color: var(--sb-border);">
                  @for (t of wr.highFrequencyPyqTopics; track t.topicId) {
                    <li class="py-2.5 flex items-center justify-between gap-3">
                      <span class="text-sm font-medium">{{ t.title }}</span>
                      <div class="flex items-center gap-2">
                        <span class="sb-label">{{ t.historicalPyqHits }} appearances</span>
                        <sb-secondary-button size="sm" (clicked)="go('/learn/' + t.topicId)">
                          Revise
                        </sb-secondary-button>
                      </div>
                    </li>
                  }
                </ul>
              }
            </sb-study-card>
          </div>

          @if (wr.recentMistakes.length > 0) {
            <sb-study-card title="Recent Mistakes & Weak Areas" subtitle="From quiz mistakes and AI Examiner evaluations">
              <ul class="m-0 pl-5 space-y-1.5 text-sm">
                @for (m of wr.recentMistakes; track m) {
                  <li>{{ m }}</li>
                }
              </ul>
            </sb-study-card>
          }

          @if (wr.keyDefinitions && wr.keyDefinitions.length > 0) {
            <sb-study-card title="Quick Definitions & Key Focus Points" subtitle="Pulled from your approved syllabus objectives and saved lessons">
              <dl class="m-0 divide-y text-sm" style="border-color: var(--sb-border);">
                @for (def of wr.keyDefinitions; track def.topicId) {
                  <div class="py-3 flex flex-col sm:flex-row sm:items-start justify-between gap-2">
                    <div class="min-w-0">
                      <dt class="font-semibold">{{ def.topicTitle }}</dt>
                      <dd class="m-0 mt-0.5 text-xs leading-relaxed" style="color: var(--sb-muted);">{{ def.summary }}</dd>
                    </div>
                    <sb-secondary-button size="sm" tone="neutral" (clicked)="go('/learn/' + def.topicId)">
                      Open
                    </sb-secondary-button>
                  </div>
                }
              </dl>
            </sb-study-card>
          }

          @if (wr.quickMermaidSyntax) {
            <sb-study-card title="Priority Concept Diagram" subtitle="Visual refresher from your red-zone lesson">
              <sb-mermaid-viewer [syntax]="wr.quickMermaidSyntax" />
            </sb-study-card>
          }

          <sb-study-card variant="flat" title="One-Page Revision Sheet" subtitle="Built strictly from your approved topics, lessons, and mistakes">
            @if (wr.revisionSheetMarkdown) {
              <sb-markdown-view [content]="wr.revisionSheetMarkdown" />
            } @else {
              <p class="text-sm m-0" style="color: var(--sb-muted);">
                Not enough syllabus or study data yet to build a revision sheet for {{ wr.subjectName }}. Approve syllabus topics and read or practice a topic first.
              </p>
            }
          </sb-study-card>
        </div>
      }
    </sb-app-shell>
  `,
})
export class WarRoomComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly curriculum = inject(CurriculumService);
  protected readonly auth = inject(AuthStore);

  protected readonly loading = signal(true);
  protected readonly subjects = signal<SubjectSummary[]>([]);
  protected readonly selectedSubjectId = signal('');
  protected readonly warRoom = signal<WarRoomResponse | null>(null);

  protected readonly readinessPercent = computed(() => {
    const wr = this.warRoom();
    if (!wr || wr.totalTopicsCount === 0) return 0;
    return Math.round((wr.masteredTopicsCount / wr.totalTopicsCount) * 100);
  });

  async ngOnInit(): Promise<void> {
    try {
      const subjs = await this.curriculum.listSubjects();
      this.subjects.set(subjs);
      if (subjs.length > 0) {
        await this.loadSubject(subjs[0].id);
      }
    } catch (err) {
      void extractApiErrorMessage(err);
    } finally {
      this.loading.set(false);
    }
  }

  async loadSubject(subjectId: string): Promise<void> {
    this.selectedSubjectId.set(subjectId);
    const wr = await firstValueFrom(this.http.get<WarRoomResponse>(`/api/war-room/subjects/${subjectId}`));
    this.warRoom.set(wr);
  }

  protected go(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
