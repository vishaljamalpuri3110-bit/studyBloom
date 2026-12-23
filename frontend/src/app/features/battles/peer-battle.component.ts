import { HttpClient } from '@angular/common/http';
import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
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
import { CurriculumService, SubjectSummary } from '../curriculum/curriculum.service';

interface RoomState {
  roomId: string;
  roomCode: string;
  title: string;
  status: 'WAITING' | 'ACTIVE' | 'COMPLETED';
  hostUserId: string;
  currentQuestionIdx: number;
  totalQuestions: number;
  marksPerQuestion: number;
  maxTotalScore: number;
  remainingSeconds: number;
  viewerAnsweredCurrent: boolean;
  viewerSelectedOption: string | null;
  activeQuestion: { index: number; questionNumber: number; marks: number; prompt: string; options: string[] } | null;
  leaderboard: Array<{ userId: string; displayName: string; score: number; answeredCount: number; ready: boolean }>;
  winnerNames: string[];
  questionResults: Array<{
    questionNumber: number;
    prompt: string;
    correctAnswer: string;
    yourAnswer: string;
    correct: boolean;
    timedOut: boolean;
    marksAwarded: number;
    marksPossible: number;
  }>;
}

@Component({
  selector: 'app-peer-battle',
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
      pageTitle="Peer Battle"
      [displayName]="auth.user()?.displayName || 'Student'"
      [examGoal]="auth.user()?.examGoal || ''"
      [xp]="auth.user()?.xp ?? 0"
      [streak]="auth.user()?.currentStreak ?? 0"
      (logoutRequested)="auth.logout()"
    >
      <sb-page-header
        title="Peer Battle"
        subtitle="Host or join a live 10-question quiz room (10 marks each, 100 total) with real-time synchronized scoring."
      />

      @if (loading()) {
        <sb-loading-state label="Loading Peer Battle..." />
      } @else if (subjects().length === 0 && !room()) {
        <sb-empty-state
          title="Create a subject first"
          description="Create a subject so you can host a 10-question battle room, or join a classmate's room code."
          character="vishu"
          pose="celebrating"
          expression="sparkle"
          actionLabel="Create Subject"
          (action)="go('/subjects')"
        />
      } @else {
        <div class="space-y-6">
          <sb-mascot-message
            character="vishu"
            pose="celebrating"
            expression="sparkle"
            size="sm"
            message="Every battle runs 10 questions worth 10 marks each (100 total). All answers and timers are validated on the backend."
          />

          @if (errorMessage()) {
            <div
              class="rounded-xl border px-4 py-2.5 text-sm"
              style="background-color: var(--sb-error-bg); border-color: var(--sb-error-border); color: var(--sb-error-text);"
              role="alert"
            >
              {{ errorMessage() }}
            </div>
          }

          @if (!room()) {
            <div class="grid grid-cols-1 md:grid-cols-2 gap-6">
              <sb-study-card title="Host a Battle Room" subtitle="10 questions · 100 marks total">
                <div class="space-y-3">
                  <div>
                    <label for="pb-subj" class="block text-xs font-medium mb-1">Subject</label>
                    <select id="pb-subj" class="sb-input" [(ngModel)]="selectedSubjectId">
                      @for (s of subjects(); track s.id) {
                        <option [value]="s.id">{{ s.name }}</option>
                      }
                    </select>
                  </div>
                  <sb-primary-button size="sm" [fullWidth]="true" [loading]="busy()" (clicked)="createRoom()">
                    Create Battle Room
                  </sb-primary-button>
                </div>
              </sb-study-card>

              <sb-study-card variant="soft" title="Join by Room Code" subtitle="Enter a 6-character code">
                <div class="space-y-3">
                  <input
                    type="text"
                    [(ngModel)]="joinCode"
                    placeholder="e.g., A7K9P2"
                    class="sb-input uppercase"
                  />
                  <sb-secondary-button size="sm" tone="lavender" [fullWidth]="true" [disabled]="!joinCode.trim()" (clicked)="joinRoom()">
                    Join Room
                  </sb-secondary-button>
                </div>
              </sb-study-card>
            </div>
          } @else {
            @if (room(); as r) {
              <div class="grid grid-cols-1 lg:grid-cols-3 gap-6">
                <sb-study-card
                  class="lg:col-span-2"
                  [title]="r.title + ' · Code: ' + r.roomCode"
                  [subtitle]="r.status === 'COMPLETED' ? 'Battle Finished · Max ' + r.maxTotalScore + ' Marks' : 'Question ' + (r.currentQuestionIdx + 1) + '/' + r.totalQuestions + ' · ' + r.marksPerQuestion + ' Marks each'"
                >
                  @if (r.status === 'WAITING') {
                    <p class="text-sm m-0 mb-4" style="color: var(--sb-muted);">
                      Share code <strong>{{ r.roomCode }}</strong> with classmates. Host can start when participants are ready (10 questions × 10 marks).
                    </p>
                    <div class="flex flex-wrap gap-2.5">
                      @if (isHost()) {
                        <sb-primary-button size="sm" (clicked)="advance()">Start 10-Question Battle</sb-primary-button>
                      } @else {
                        <sb-secondary-button size="sm" tone="lavender" (clicked)="toggleReady(true)">Ready Up</sb-secondary-button>
                      }
                    </div>
                  } @else if (r.status === 'ACTIVE' && r.activeQuestion; as q) {
                    <div class="space-y-4">
                      <div class="flex flex-wrap items-center justify-between gap-2 text-xs font-semibold">
                        <span class="rounded-full px-2.5 py-1" style="background-color: var(--sb-lavender); color: var(--sb-primary-hover);">
                          {{ q.questionNumber }}/{{ r.totalQuestions }} · {{ q.marks }} Marks
                        </span>
                        <span
                          class="rounded-full px-2.5 py-1"
                          [style.background-color]="displaySeconds() <= 5 ? 'var(--sb-error-bg)' : 'var(--sb-background)'"
                          [style.color]="displaySeconds() <= 5 ? 'var(--sb-error-text)' : 'var(--sb-text)'"
                        >
                          {{ displaySeconds() }}s remaining
                        </span>
                      </div>

                      <p class="text-base font-medium m-0 leading-relaxed">{{ q.prompt }}</p>

                      <div class="space-y-2">
                        @for (opt of q.options; track opt) {
                          <button
                            type="button"
                            class="w-full text-left px-4 py-3 rounded-xl border text-sm transition-colors"
                            [disabled]="r.viewerAnsweredCurrent || displaySeconds() === 0 || submitting()"
                            [style.background-color]="r.viewerSelectedOption === opt ? 'var(--sb-lavender)' : 'var(--sb-surface)'"
                            [style.border-color]="r.viewerSelectedOption === opt ? 'var(--sb-primary)' : 'var(--sb-border)'"
                            [style.cursor]="r.viewerAnsweredCurrent ? 'default' : 'pointer'"
                            (click)="submitAnswer(q.index, opt)"
                          >
                            {{ opt }}
                          </button>
                        }
                      </div>

                      @if (r.viewerAnsweredCurrent) {
                        <p class="text-xs font-medium m-0" style="color: var(--sb-success-text);">
                          Answer locked in. Waiting for next question...
                        </p>
                      } @else if (displaySeconds() === 0) {
                        <p class="text-xs font-medium m-0" style="color: var(--sb-warning-text);">
                          Time is up for this question. Advancing...
                        </p>
                      }

                      @if (isHost()) {
                        <div class="pt-2 flex justify-end">
                          <sb-secondary-button size="sm" tone="lavender" (clicked)="advance()">
                            {{ q.questionNumber >= r.totalQuestions ? 'Finish Battle & Score' : 'Next Question' }}
                          </sb-secondary-button>
                        </div>
                      }
                    </div>
                  } @else {
                    <div class="space-y-5">
                      <div class="rounded-xl border p-4" style="background-color: var(--sb-mint); border-color: var(--sb-success-border); color: var(--sb-success-text);">
                        <p class="m-0 text-sm font-semibold">
                          Winner: {{ r.winnerNames.length > 0 ? r.winnerNames.join(' & ') : 'Completed' }}
                        </p>
                        <p class="m-0 mt-1 text-xs">All {{ r.totalQuestions }} questions scored out of {{ r.maxTotalScore }} marks.</p>
                      </div>

                      @if (r.questionResults.length > 0) {
                        <div class="space-y-2.5">
                          <p class="sb-label m-0 text-xs font-semibold">Your Question-Wise Performance</p>
                          <ul class="list-none m-0 p-0 divide-y text-xs" style="border-color: var(--sb-border);">
                            @for (qr of r.questionResults; track qr.questionNumber) {
                              <li class="py-2.5 space-y-1">
                                <div class="flex items-center justify-between gap-2">
                                  <span class="font-semibold">Q{{ qr.questionNumber }}/{{ r.totalQuestions }}: {{ qr.prompt }}</span>
                                  <span
                                    class="shrink-0 font-semibold"
                                    [style.color]="qr.correct ? 'var(--sb-success-text)' : 'var(--sb-error-text)'"
                                  >
                                    {{ qr.marksAwarded }}/{{ qr.marksPossible }}
                                  </span>
                                </div>
                                <p class="m-0" style="color: var(--sb-muted);">
                                  Your answer: {{ qr.timedOut && !qr.yourAnswer ? 'Timed out (unanswered)' : (qr.yourAnswer || 'Unanswered') }} · Correct: {{ qr.correctAnswer }}
                                </p>
                              </li>
                            }
                          </ul>
                        </div>
                      }
                    </div>
                  }
                </sb-study-card>

                <sb-study-card title="Live Scoreboard" [subtitle]="'Out of ' + r.maxTotalScore + ' marks'">
                  <ul class="list-none m-0 p-0 divide-y text-sm" style="border-color: var(--sb-border);">
                    @for (p of r.leaderboard; track p.userId; let idx = $index) {
                      <li class="py-2.5 flex items-center justify-between gap-2">
                        <span class="truncate">#{{ idx + 1 }} {{ p.displayName }}</span>
                        <span class="font-semibold shrink-0">{{ p.score }} / {{ r.maxTotalScore }}</span>
                      </li>
                    }
                  </ul>
                  <div class="pt-4 mt-4 border-t" style="border-color: var(--sb-border);">
                    <sb-secondary-button size="sm" tone="neutral" [fullWidth]="true" (clicked)="leaveRoom()">
                      Leave Room
                    </sb-secondary-button>
                  </div>
                </sb-study-card>
              </div>
            }
          }
        </div>
      }
    </sb-app-shell>
  `,
})
export class PeerBattleComponent implements OnInit, OnDestroy {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly curriculum = inject(CurriculumService);
  protected readonly auth = inject(AuthStore);

  protected readonly loading = signal(true);
  protected readonly busy = signal(false);
  protected readonly submitting = signal(false);
  protected readonly errorMessage = signal('');
  protected readonly subjects = signal<SubjectSummary[]>([]);
  protected readonly room = signal<RoomState | null>(null);
  protected readonly displaySeconds = signal(30);

  protected selectedSubjectId = '';
  protected joinCode = '';
  private pollHandle: ReturnType<typeof setInterval> | null = null;
  private tickHandle: ReturnType<typeof setInterval> | null = null;
  private lastAutoAdvanceIdx = -1;

  async ngOnInit(): Promise<void> {
    try {
      const subjs = await this.curriculum.listSubjects();
      this.subjects.set(subjs);
      if (subjs.length > 0) this.selectedSubjectId = subjs[0].id;
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.loading.set(false);
    }
  }

  ngOnDestroy(): void {
    if (this.pollHandle) clearInterval(this.pollHandle);
    if (this.tickHandle) clearInterval(this.tickHandle);
  }

  protected isHost(): boolean {
    const r = this.room();
    const u = this.auth.user();
    return Boolean(r && u && r.hostUserId === u.id);
  }

  async createRoom(): Promise<void> {
    if (!this.selectedSubjectId) return;
    this.busy.set(true);
    this.errorMessage.set('');
    try {
      await this.auth.ensureCsrfCookie();
      const state = await firstValueFrom(
        this.http.post<RoomState>('/api/battles/rooms', { subjectId: this.selectedSubjectId })
      );
      this.applyState(state);
      this.startSync(state.roomCode);
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.busy.set(false);
    }
  }

  async joinRoom(): Promise<void> {
    const code = this.joinCode.trim().toUpperCase();
    if (!code) return;
    this.busy.set(true);
    this.errorMessage.set('');
    try {
      await this.auth.ensureCsrfCookie();
      const state = await firstValueFrom(this.http.post<RoomState>(`/api/battles/rooms/${code}/join`, {}));
      this.applyState(state);
      this.startSync(state.roomCode);
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.busy.set(false);
    }
  }

  async toggleReady(ready: boolean): Promise<void> {
    const code = this.room()?.roomCode;
    if (!code) return;
    await this.auth.ensureCsrfCookie();
    this.applyState(await firstValueFrom(this.http.post<RoomState>(`/api/battles/rooms/${code}/ready`, { ready })));
  }

  async advance(): Promise<void> {
    const code = this.room()?.roomCode;
    if (!code) return;
    try {
      await this.auth.ensureCsrfCookie();
      this.applyState(await firstValueFrom(this.http.post<RoomState>(`/api/battles/rooms/${code}/advance`, {})));
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    }
  }

  async submitAnswer(questionIdx: number, selectedOption: string): Promise<void> {
    const code = this.room()?.roomCode;
    if (!code || this.submitting()) return;
    this.submitting.set(true);
    try {
      await this.auth.ensureCsrfCookie();
      this.applyState(
        await firstValueFrom(
          this.http.post<RoomState>(`/api/battles/rooms/${code}/answer`, { questionIdx, selectedOption })
        )
      );
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.submitting.set(false);
    }
  }

  private applyState(state: RoomState): void {
    this.room.set(state);
    this.displaySeconds.set(state.remainingSeconds);
  }

  private startSync(code: string): void {
    if (this.pollHandle) clearInterval(this.pollHandle);
    if (this.tickHandle) clearInterval(this.tickHandle);

    this.pollHandle = setInterval(async () => {
      try {
        const state = await firstValueFrom(this.http.get<RoomState>(`/api/battles/rooms/${code}`));
        this.applyState(state);
        if (state.status === 'COMPLETED' && this.pollHandle) {
          clearInterval(this.pollHandle);
          this.pollHandle = null;
        }
      } catch {
        // Keep silent during brief reconnects
      }
    }, 2500);

    this.tickHandle = setInterval(() => {
      const r = this.room();
      if (!r || r.status !== 'ACTIVE') return;
      const next = Math.max(0, this.displaySeconds() - 1);
      this.displaySeconds.set(next);
      if (next === 0 && this.lastAutoAdvanceIdx !== r.currentQuestionIdx) {
        this.lastAutoAdvanceIdx = r.currentQuestionIdx;
        void this.advance();
      }
    }, 1000);
  }

  protected leaveRoom(): void {
    if (this.pollHandle) clearInterval(this.pollHandle);
    if (this.tickHandle) clearInterval(this.tickHandle);
    this.pollHandle = null;
    this.tickHandle = null;
    this.lastAutoAdvanceIdx = -1;
    this.room.set(null);
    this.errorMessage.set('');
  }

  protected go(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
