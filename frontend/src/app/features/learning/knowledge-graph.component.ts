import { Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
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
  TopicCardComponent,
} from '../../shared/ui';
import { KnowledgeGraphData, LearningApiService } from './learning-api.service';

@Component({
  selector: 'app-knowledge-graph',
  standalone: true,
  imports: [
    AppShellComponent,
    PageHeaderComponent,
    StudyCardComponent,
    TopicCardComponent,
    MasteryBadgeComponent,
    PrimaryButtonComponent,
    SecondaryButtonComponent,
    EmptyStateComponent,
    LoadingStateComponent,
  ],
  template: `
    <sb-app-shell
      pageTitle="Knowledge Graph"
      [displayName]="auth.user()?.displayName || 'Student'"
      [examGoal]="auth.user()?.examGoal || ''"
      [xp]="auth.user()?.xp ?? 0"
      [streak]="auth.user()?.currentStreak ?? 0"
      (logoutRequested)="auth.logout()"
    >
      <sb-page-header
        eyebrow="Prerequisite Graph"
        [title]="graph()?.subjectName ? graph()!.subjectName + ' Knowledge Map' : 'Knowledge Map'"
        subtitle="See how topics depend on prerequisites, identify weak zones, and unlock advanced units."
      >
        <div actions>
          <sb-secondary-button size="sm" tone="neutral" (clicked)="go('/subjects/' + subjectId)">
            Back to Subject
          </sb-secondary-button>
        </div>
      </sb-page-header>

      @if (loading()) {
        <sb-loading-state label="Building prerequisite graph..." />
      } @else if (errorMessage()) {
        <sb-study-card title="Could not load knowledge graph">
          <p class="text-sm m-0" style="color: var(--sb-error-text);">{{ errorMessage() }}</p>
        </sb-study-card>
      } @else if (graph(); as g) {
        @if (g.nodes.length === 0) {
          <sb-empty-state
            title="No topics in this subject yet"
            description="Upload and approve a syllabus to build your prerequisite knowledge graph."
            character="manii"
            pose="explaining"
            expression="warm"
            actionLabel="Go to Syllabus"
            (action)="go('/syllabus?subjectId=' + g.subjectId)"
          />
        } @else {
          <div class="space-y-6">
            @if (g.recommendedNext.length > 0) {
              <sb-study-card title="Recommended Next Topics" subtitle="Unlocked topics with the highest room for growth">
                <div class="flex flex-wrap gap-2.5">
                  @for (rec of g.recommendedNext; track rec.topicId) {
                    <sb-primary-button size="sm" (clicked)="go('/learn/' + rec.topicId)">
                      {{ rec.title }} ({{ rec.masteryScore }}%)
                    </sb-primary-button>
                  }
                </div>
              </sb-study-card>
            }

            <div class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
              @for (node of g.nodes; track node.topicId) {
                <div (click)="selectedNode.set(node)" class="cursor-pointer">
                  <sb-topic-card
                    [title]="node.title"
                    [unitLabel]="node.unitName"
                    [estimatedMinutes]="node.estimatedMinutes"
                    [masteryScore]="node.masteryScore"
                    [locked]="node.locked"
                    [lockReason]="node.lockReason || ''"
                    (selected)="go('/learn/' + node.topicId)"
                  />
                </div>
              }
            </div>

            @if (selectedNode(); as sel) {
              <sb-study-card [title]="sel.title" [subtitle]="sel.unitName">
                <div class="flex flex-wrap items-center justify-between gap-3 mb-3">
                  <sb-mastery-badge [score]="sel.masteryScore" />
                  <span class="sb-label">Estimated: {{ sel.estimatedMinutes }} min</span>
                </div>
                <p class="text-sm m-0 mb-3" style="color: var(--sb-muted);">
                  {{ sel.description || 'Review this topic in Learning Studio.' }}
                </p>
                @if (sel.prerequisiteTitles.length > 0) {
                  <p class="text-xs m-0 mb-3">
                    <strong>Prerequisites:</strong> {{ sel.prerequisiteTitles.join(', ') }}
                  </p>
                }
                @if (sel.locked && sel.lockReason) {
                  <p class="text-xs m-0 mb-3" style="color: var(--sb-warning-text);">{{ sel.lockReason }}</p>
                }
                <sb-primary-button size="sm" [disabled]="sel.locked" (clicked)="go('/learn/' + sel.topicId)">
                  Open Learning Studio
                </sb-primary-button>
              </sb-study-card>
            }
          </div>
        }
      }
    </sb-app-shell>
  `,
})
export class KnowledgeGraphComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly api = inject(LearningApiService);
  protected readonly auth = inject(AuthStore);

  protected subjectId = '';
  protected readonly loading = signal(true);
  protected readonly errorMessage = signal('');
  protected readonly graph = signal<KnowledgeGraphData | null>(null);
  protected readonly selectedNode = signal<KnowledgeGraphData['nodes'][number] | null>(null);

  async ngOnInit(): Promise<void> {
    this.subjectId = this.route.snapshot.paramMap.get('subjectId') ?? '';
    if (!this.subjectId) {
      await this.router.navigateByUrl('/subjects');
      return;
    }
    try {
      this.graph.set(await this.api.getKnowledgeGraph(this.subjectId));
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.loading.set(false);
    }
  }

  protected go(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
