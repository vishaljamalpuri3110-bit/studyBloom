import { HttpClient } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AuthStore } from '../../core/auth/auth.store';
import { extractApiErrorMessage } from '../../core/http/api.interceptor';
import {
  AppShellComponent,
  EmptyStateComponent,
  LoadingStateComponent,
  MascotMessageComponent,
  PageHeaderComponent,
  PrimaryButtonComponent,
  SecondaryButtonComponent,
  StudyCardComponent,
} from '../../shared/ui';
import { CurriculumService, SubjectSummary, TopicItem } from '../curriculum/curriculum.service';

interface VivaTurn {
  round: number;
  question: string;
  studentAnswer: string | null;
  scoreOutOf10: number | null;
  feedback: string | null;
}

interface VivaSession {
  id: string;
  topicId: string;
  topicTitle: string;
  status: 'ACTIVE' | 'COMPLETED';
  currentRound: number;
  maxRounds: number;
  averageScore: number;
  turns: VivaTurn[];
}

@Component({
  selector: 'app-viva-simulator',
  standalone: true,
  imports: [
    FormsModule,
    AppShellComponent,
    PageHeaderComponent,
    StudyCardComponent,
    PrimaryButtonComponent,
    SecondaryButtonComponent,
    MascotMessageComponent,
    EmptyStateComponent,
    LoadingStateComponent,
  ],
  template: `
    <sb-app-shell
      pageTitle="Viva Simulator"
      [displayName]="auth.user()?.displayName || 'Student'"
      [examGoal]="auth.user()?.examGoal || ''"
      [xp]="auth.user()?.xp ?? 0"
      [streak]="auth.user()?.currentStreak ?? 0"
      (logoutRequested)="auth.logout()"
    >
      <sb-page-header
        eyebrow="Oral Assessment Practice"
        title="Viva Simulator"
        subtitle="Progressive oral exam rounds with follow-up probes and optional browser voice support."
      />

      @if (loading()) {
        <sb-loading-state label="Loading Viva Simulator..." />
      } @else if (subjects().length === 0) {
        <sb-empty-state
          title="Create a subject first"
          description="Approve syllabus topics to start an oral viva round."
          character="vishu"
          pose="celebrating"
          expression="happy"
          actionLabel="Go to Subjects"
          (action)="go('/subjects')"
        />
      } @else {
        <div class="space-y-6">
          <sb-mascot-message
            character="vishu"
            pose="celebrating"
            expression="happy"
            size="sm"
            message="Answer concisely in text or use browser speech recognition if available—each round adapts its follow-up question."
          />

          @if (errorMessage()) {
            <div
              class="rounded-xl border px-4 py-2.5 text-sm"
              style="background-color: var(--sb-error-bg); border-color: var(--sb-error-border); color: var(--sb-error-text);"
            >
              {{ errorMessage() }}
            </div>
          }

          <div class="grid grid-cols-1 lg:grid-cols-3 gap-6">
            <sb-study-card title="Start Viva Round" subtitle="Choose a topic">
              <div class="space-y-3">
                <div>
                  <label for="vv-subj" class="block text-xs font-medium mb-1">Subject</label>
                  <select
                    id="vv-subj"
                    class="w-full px-3 py-2 rounded-xl border text-sm"
                    style="background-color: var(--sb-surface); border-color: var(--sb-border);"
                    [ngModel]="selectedSubjectId()"
                    (ngModelChange)="onSubjectChange($event)"
                  >
                    @for (s of subjects(); track s.id) {
                      <option [value]="s.id">{{ s.name }}</option>
                    }
                  </select>
                </div>

                <div>
                  <label for="vv-topic" class="block text-xs font-medium mb-1">Topic</label>
                  <select
                    id="vv-topic"
                    class="w-full px-3 py-2 rounded-xl border text-sm"
                    style="background-color: var(--sb-surface); border-color: var(--sb-border);"
                    [(ngModel)]="selectedTopicId"
                  >
                    @for (t of topics(); track t.id) {
                      <option [value]="t.id">{{ t.title }}</option>
                    }
                  </select>
                </div>

                <sb-primary-button size="sm" [fullWidth]="true" [disabled]="!selectedTopicId" [loading]="starting()" (clicked)="start()">
                  Start 3-Round Viva
                </sb-primary-button>
              </div>
            </sb-study-card>

            <sb-study-card
              class="lg:col-span-2"
              [title]="session()?.topicTitle || 'Viva Transcript'"
              [subtitle]="session() ? 'Round ' + session()!.currentRound + ' / ' + session()!.maxRounds + ' · Status: ' + session()!.status : 'Start a session to begin'"
            >
              @if (session(); as sess) {
                <div class="space-y-4">
                  @for (turn of sess.turns; track turn.round) {
                    <div class="p-3.5 rounded-xl border space-y-2 text-sm" style="background-color: var(--sb-background); border-color: var(--sb-border);">
                      <p class="m-0 font-semibold">Round {{ turn.round }}: {{ turn.question }}</p>
                      @if (turn.studentAnswer) {
                        <p class="m-0"><strong>Your response:</strong> {{ turn.studentAnswer }}</p>
                        <p class="m-0" style="color: var(--sb-primary);">
                          <strong>Score: {{ turn.scoreOutOf10 }}/10</strong> — {{ turn.feedback }}
                        </p>
                      }
                    </div>
                  }

                  @if (sess.status === 'ACTIVE') {
                    <div class="space-y-2.5 pt-2">
                      <textarea
                        rows="3"
                        [(ngModel)]="responseText"
                        placeholder="Type your oral response..."
                        class="w-full px-3.5 py-2.5 rounded-xl border text-sm"
                        style="border-color: var(--sb-border);"
                      ></textarea>
                      <div class="flex flex-wrap justify-between gap-2">
                        <sb-secondary-button size="sm" tone="neutral" (clicked)="speakLatestQuestion()">
                          Read Question Aloud
                        </sb-secondary-button>
                        <sb-primary-button size="sm" [disabled]="!responseText.trim()" [loading]="submitting()" (clicked)="respond()">
                          Submit Response
                        </sb-primary-button>
                      </div>
                    </div>
                  } @else {
                    <div class="p-3.5 rounded-xl border text-sm" style="background-color: var(--sb-success-bg); border-color: var(--sb-success-border); color: var(--sb-success-text);">
                      Viva completed! Average Score: <strong>{{ sess.averageScore }}/10</strong>
                    </div>
                  }
                </div>
              } @else {
                <p class="text-sm m-0" style="color: var(--sb-muted);">
                  Select a topic on the left and click "Start 3-Round Viva".
                </p>
              }
            </sb-study-card>
          </div>
        </div>
      }
    </sb-app-shell>
  `,
})
export class VivaSimulatorComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly curriculum = inject(CurriculumService);
  protected readonly auth = inject(AuthStore);

  protected readonly loading = signal(true);
  protected readonly starting = signal(false);
  protected readonly submitting = signal(false);
  protected readonly errorMessage = signal('');
  protected readonly subjects = signal<SubjectSummary[]>([]);
  protected readonly topics = signal<TopicItem[]>([]);
  protected readonly selectedSubjectId = signal('');
  protected readonly session = signal<VivaSession | null>(null);

  protected selectedTopicId = '';
  protected responseText = '';

  async ngOnInit(): Promise<void> {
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

  async onSubjectChange(subjectId: string): Promise<void> {
    this.selectedSubjectId.set(subjectId);
    const detail = await this.curriculum.getSubject(subjectId);
    const list = detail.units.flatMap((u) => u.topics);
    this.topics.set(list);
    this.selectedTopicId = list[0]?.id ?? '';
  }

  async start(): Promise<void> {
    if (!this.selectedTopicId) return;
    this.starting.set(true);
    this.errorMessage.set('');
    try {
      await this.auth.ensureCsrfCookie();
      const s = await firstValueFrom(
        this.http.post<VivaSession>('/api/viva/start', { topicId: this.selectedTopicId, maxRounds: 3 })
      );
      this.session.set(s);
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.starting.set(false);
    }
  }

  async respond(): Promise<void> {
    const sess = this.session();
    if (!sess || !this.responseText.trim()) return;
    this.submitting.set(true);
    try {
      await this.auth.ensureCsrfCookie();
      const updated = await firstValueFrom(
        this.http.post<VivaSession>(`/api/viva/${sess.id}/respond`, { response: this.responseText.trim() })
      );
      this.responseText = '';
      this.session.set(updated);
      await this.auth.restoreSession();
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.submitting.set(false);
    }
  }

  protected speakLatestQuestion(): void {
    const sess = this.session();
    if (!sess || typeof window === 'undefined' || !('speechSynthesis' in window)) return;
    const last = sess.turns[sess.turns.length - 1];
    if (last?.question) {
      window.speechSynthesis.cancel();
      window.speechSynthesis.speak(new SpeechSynthesisUtterance(last.question));
    }
  }

  protected go(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
