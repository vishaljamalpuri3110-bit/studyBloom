import { HttpClient } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AuthStore } from '../../core/auth/auth.store';
import { extractApiErrorMessage } from '../../core/http/api.interceptor';
import {
  AppShellComponent,
  EmptyStateComponent,
  LoadingStateComponent,
  PageHeaderComponent,
  PrimaryButtonComponent,
  SecondaryButtonComponent,
  StudyCardComponent,
  TopicCardComponent,
} from '../../shared/ui';
import { CurriculumService, SubjectDetail } from './curriculum.service';

@Component({
  selector: 'app-subject-detail',
  standalone: true,
  imports: [
    AppShellComponent,
    PageHeaderComponent,
    StudyCardComponent,
    TopicCardComponent,
    PrimaryButtonComponent,
    SecondaryButtonComponent,
    EmptyStateComponent,
    LoadingStateComponent,
  ],
  template: `
    <sb-app-shell
      [pageTitle]="subject()?.name || 'Subject'"
      [displayName]="auth.user()?.displayName || 'Student'"
      [examGoal]="auth.user()?.examGoal || ''"
      [xp]="auth.user()?.xp ?? 0"
      [streak]="auth.user()?.currentStreak ?? 0"
      (logoutRequested)="auth.logout()"
    >
      <sb-page-header
        [eyebrow]="subject()?.code || 'Subject'"
        [title]="subject()?.name || 'Subject Details'"
        [subtitle]="subject()?.targetExamDate ? 'Target exam: ' + subject()?.targetExamDate : 'Syllabus units and topics'"
      >
        <div actions class="flex flex-wrap items-center gap-2.5">
          <sb-secondary-button size="sm" tone="neutral" (clicked)="go('/subjects')">
            All Subjects
          </sb-secondary-button>
          @if (subject()) {
            <sb-secondary-button size="sm" tone="lavender" (clicked)="go('/knowledge-map/' + subject()!.id)">
              Knowledge Map
            </sb-secondary-button>
            <sb-secondary-button size="sm" tone="neutral" (clicked)="go('/practice/' + subject()!.id + '?mode=exam')">
              Exam Simulation
            </sb-secondary-button>
            <sb-primary-button size="sm" (clicked)="go('/syllabus?subjectId=' + subject()!.id)">
              Manage Syllabus
            </sb-primary-button>
          }
        </div>
      </sb-page-header>

      @if (loading()) {
        <sb-loading-state label="Loading subject curriculum..." />
      } @else if (errorMessage()) {
        <sb-study-card title="Could not load subject">
          <p class="text-sm m-0 mb-4" style="color: var(--sb-error-text);">{{ errorMessage() }}</p>
          <sb-secondary-button size="sm" (clicked)="go('/subjects')">Back to Subjects</sb-secondary-button>
        </sb-study-card>
      } @else if (subject(); as s) {
        @if (s.units.length === 0) {
          <sb-empty-state
            title="No syllabus approved yet"
            description="Upload your syllabus PDF and approve the decomposed unit structure to populate topics here."
            character="manii"
            pose="explaining"
            expression="warm"
            actionLabel="Upload & Decompose Syllabus"
            (action)="go('/syllabus?subjectId=' + s.id)"
          />
        } @else {
          <div class="space-y-8">
            @for (unit of s.units; track unit.id) {
              <section>
                <div class="mb-3">
                  <h2 class="sb-section-title m-0">{{ unit.title }}</h2>
                  @if (unit.description) {
                    <p class="sb-label m-0 mt-1">{{ unit.description }}</p>
                  }
                </div>
                <div class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
                  @for (topic of unit.topics; track topic.id) {
                    <sb-topic-card
                      [title]="topic.title"
                      [unitLabel]="topic.moduleName || unit.title"
                      [estimatedMinutes]="topic.estimatedMinutes"
                      [masteryScore]="masteryFor(topic.id)"
                      (selected)="go('/learn/' + topic.id)"
                    />
                  }
                </div>
              </section>
            }
          </div>
        }
      }
    </sb-app-shell>
  `,
})
export class SubjectDetailComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly http = inject(HttpClient);
  private readonly curriculum = inject(CurriculumService);
  protected readonly auth = inject(AuthStore);

  protected readonly loading = signal(true);
  protected readonly errorMessage = signal('');
  protected readonly subject = signal<SubjectDetail | null>(null);
  private readonly masteryByTopic = signal<Record<string, number>>({});

  async ngOnInit(): Promise<void> {
    const subjectId = this.route.snapshot.paramMap.get('subjectId');
    if (!subjectId) {
      await this.router.navigateByUrl('/subjects');
      return;
    }
    try {
      const [detail, readiness] = await Promise.all([
        this.curriculum.getSubject(subjectId),
        firstValueFrom(
          this.http.get<{ topics: Array<{ topicId: string; masteryScore: number }> }>(
            `/api/mastery/subjects/${subjectId}`
          )
        ).catch(() => ({ topics: [] })),
      ]);
      this.subject.set(detail);
      const map: Record<string, number> = {};
      for (const t of readiness.topics) {
        map[t.topicId] = t.masteryScore;
      }
      this.masteryByTopic.set(map);
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.loading.set(false);
    }
  }

  protected masteryFor(topicId: string): number {
    return this.masteryByTopic()[topicId] ?? 0;
  }

  protected go(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
