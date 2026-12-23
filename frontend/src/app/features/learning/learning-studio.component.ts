import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthStore } from '../../core/auth/auth.store';
import { extractApiErrorMessage } from '../../core/http/api.interceptor';
import {
  AppShellComponent,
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
import { LearningApiService, LessonResponse } from './learning-api.service';

@Component({
  selector: 'app-learning-studio',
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
    LoadingStateComponent,
    MermaidViewerComponent,
    MarkdownViewComponent,
  ],
  template: `
    <sb-app-shell
      pageTitle="Learning Studio"
      [displayName]="auth.user()?.displayName || 'Student'"
      [examGoal]="auth.user()?.examGoal || ''"
      [xp]="auth.user()?.xp ?? 0"
      [streak]="auth.user()?.currentStreak ?? 0"
      (logoutRequested)="auth.logout()"
    >
      @if (loading()) {
        <sb-loading-state label="Preparing your topic lesson..." />
      } @else if (errorMessage()) {
        <sb-study-card title="Could not open topic">
          <p class="text-sm m-0 mb-4" style="color: var(--sb-error-text);">{{ errorMessage() }}</p>
          <sb-secondary-button size="sm" (clicked)="go('/subjects')">Back to Subjects</sb-secondary-button>
        </sb-study-card>
      } @else if (lesson(); as l) {
        <sb-page-header
          [eyebrow]="l.subjectName + ' · ' + l.unitName"
          [title]="l.topicTitle"
          [subtitle]="'Estimated study time: ' + l.estimatedMinutes + ' min'"
        >
          <div actions class="flex flex-wrap items-center gap-2.5">
            <sb-mastery-badge [score]="l.masteryScore" />
            <sb-secondary-button size="sm" tone="neutral" (clicked)="go('/practice/' + l.topicId)">
              Take Mini-Test
            </sb-secondary-button>
            <sb-primary-button
              size="sm"
              [loading]="completing()"
              [disabled]="l.completed"
              (clicked)="markComplete()"
            >
              {{ l.completed ? 'Lesson Completed' : 'Mark Lesson Read' }}
            </sb-primary-button>
          </div>
        </sb-page-header>

        <div class="space-y-6">
          <sb-mascot-message
            character="manii"
            pose="explaining"
            expression="warm"
            size="md"
            message="Reading builds your foundation (15%), while practice quizzes and flashcards drive full exam mastery."
          />

          @if (statusMessage()) {
            <div
              class="rounded-xl border px-4 py-2.5 text-sm"
              style="background-color: var(--sb-success-bg); border-color: var(--sb-success-border); color: var(--sb-success-text);"
            >
              {{ statusMessage() }}
            </div>
          }

          <div class="grid grid-cols-1 lg:grid-cols-3 gap-6">
            <div class="lg:col-span-2 space-y-6">
              <sb-study-card title="Concept Explanation" subtitle="Clear intuition & principles">
                <div cardHeaderAction>
                  <sb-secondary-button size="sm" tone="neutral" [loading]="regenerating()" (clicked)="regenerate()">
                    Refresh Material
                  </sb-secondary-button>
                </div>
                <sb-markdown-view [content]="l.conceptExplanation" />
              </sb-study-card>

              <sb-study-card variant="soft" title="Step-by-Step Breakdown" subtitle="Structured learning path">
                <ol class="m-0 pl-5 space-y-2.5 text-sm">
                  @for (step of l.steps; track $index) {
                    <li class="leading-relaxed">{{ step }}</li>
                  }
                </ol>
              </sb-study-card>

              @if (l.examples.length > 0) {
                <sb-study-card title="Worked Examples" subtitle="Concrete walk-throughs">
                  <ul class="list-none m-0 p-0 space-y-3">
                    @for (ex of l.examples; track $index) {
                      <li class="p-3.5 rounded-xl border text-sm leading-relaxed" style="background-color: var(--sb-background); border-color: var(--sb-border);">
                        {{ ex }}
                      </li>
                    }
                  </ul>
                </sb-study-card>
              }

              @if (l.mermaidSyntax) {
                <sb-study-card title="Visual Diagram" subtitle="Concept structure">
                  <sb-mermaid-viewer [syntax]="l.mermaidSyntax" [fallbackText]="l.conceptExplanation" />
                </sb-study-card>
              }
            </div>

            <div class="space-y-6">
              <sb-study-card title="Personal Study Notes" subtitle="Saved to your topic workspace">
                <textarea
                  rows="6"
                  [(ngModel)]="notesText"
                  placeholder="Write your own summary, formulas, or edge cases..."
                  class="w-full px-3 py-2.5 rounded-xl border text-sm outline-none mb-3"
                  style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text);"
                ></textarea>
                <sb-secondary-button size="sm" [fullWidth]="true" [loading]="savingNotes()" (clicked)="saveNotes()">
                  Save Notes
                </sb-secondary-button>
              </sb-study-card>

              <sb-study-card title="Topic Actions" subtitle="Practice & visualize">
                <div class="space-y-2.5">
                  <sb-primary-button size="sm" [fullWidth]="true" (clicked)="go('/practice/' + l.topicId)">
                    Adaptive Practice Quiz
                  </sb-primary-button>
                  <sb-secondary-button size="sm" [fullWidth]="true" [loading]="generatingCards()" (clicked)="generateCards()">
                    Generate Topic Flashcards
                  </sb-secondary-button>
                  <sb-secondary-button size="sm" [fullWidth]="true" (clicked)="go('/knowledge-map/' + l.subjectId)">
                    View Knowledge Graph
                  </sb-secondary-button>
                  <sb-secondary-button size="sm" [fullWidth]="true" (clicked)="go('/ai-tutor')">
                    Ask AI Tutor
                  </sb-secondary-button>
                </div>
              </sb-study-card>

              @if (l.prerequisites.length > 0 || l.relatedTopics.length > 0) {
                <sb-study-card title="Connected Topics" subtitle="Prerequisites & related units">
                  @if (l.prerequisites.length > 0) {
                    <p class="sb-label m-0 mb-1.5">Prerequisites</p>
                    <div class="flex flex-wrap gap-1.5 mb-3">
                      @for (p of l.prerequisites; track p.id) {
                        <sb-secondary-button size="sm" (clicked)="go('/learn/' + p.id)">{{ p.title }}</sb-secondary-button>
                      }
                    </div>
                  }
                  @if (l.relatedTopics.length > 0) {
                    <p class="sb-label m-0 mb-1.5">Related topics</p>
                    <div class="flex flex-wrap gap-1.5">
                      @for (r of l.relatedTopics; track r.id) {
                        <sb-secondary-button size="sm" (clicked)="go('/learn/' + r.id)">{{ r.title }}</sb-secondary-button>
                      }
                    </div>
                  }
                </sb-study-card>
              }
            </div>
          </div>
        </div>
      }
    </sb-app-shell>
  `,
})
export class LearningStudioComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly api = inject(LearningApiService);
  protected readonly auth = inject(AuthStore);

  protected readonly loading = signal(true);
  protected readonly regenerating = signal(false);
  protected readonly completing = signal(false);
  protected readonly savingNotes = signal(false);
  protected readonly generatingCards = signal(false);
  protected readonly errorMessage = signal('');
  protected readonly statusMessage = signal('');
  protected readonly lesson = signal<LessonResponse | null>(null);
  protected notesText = '';

  async ngOnInit(): Promise<void> {
    this.route.paramMap.subscribe(async (params) => {
      const topicId = params.get('topicId');
      if (!topicId) return;
      await this.loadLesson(topicId);
    });
  }

  private async loadLesson(topicId: string): Promise<void> {
    this.loading.set(true);
    this.errorMessage.set('');
    try {
      const res = await this.api.getLesson(topicId);
      this.lesson.set(res);
      this.notesText = res.personalNotes ?? '';
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.loading.set(false);
    }
  }

  async regenerate(): Promise<void> {
    const l = this.lesson();
    if (!l) return;
    this.regenerating.set(true);
    try {
      const updated = await this.api.regenerateLesson(l.topicId);
      this.lesson.set(updated);
      this.statusMessage.set('Learning material refreshed.');
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.regenerating.set(false);
    }
  }

  async saveNotes(): Promise<void> {
    const l = this.lesson();
    if (!l) return;
    this.savingNotes.set(true);
    try {
      this.lesson.set(await this.api.saveNotes(l.topicId, this.notesText));
      this.statusMessage.set('Personal notes saved.');
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.savingNotes.set(false);
    }
  }

  async markComplete(): Promise<void> {
    const l = this.lesson();
    if (!l) return;
    this.completing.set(true);
    try {
      this.lesson.set(await this.api.markLessonComplete(l.topicId));
      await this.auth.restoreSession();
      this.statusMessage.set('Lesson marked as read (+15 XP).');
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.completing.set(false);
    }
  }

  async generateCards(): Promise<void> {
    const l = this.lesson();
    if (!l) return;
    this.generatingCards.set(true);
    try {
      const cards = await this.api.generateFlashcards(l.topicId);
      this.statusMessage.set(`Generated ${cards.length} flashcards for ${l.topicTitle}. View them in Flashcards.`);
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.generatingCards.set(false);
    }
  }

  protected go(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
