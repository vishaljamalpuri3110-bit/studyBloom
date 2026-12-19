import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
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
import { FlashcardItem, LearningApiService } from './learning-api.service';

@Component({
  selector: 'app-flashcards',
  standalone: true,
  imports: [
    FormsModule,
    ReactiveFormsModule,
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
      pageTitle="Flashcards"
      [displayName]="auth.user()?.displayName || 'Student'"
      [examGoal]="auth.user()?.examGoal || ''"
      [xp]="auth.user()?.xp ?? 0"
      [streak]="auth.user()?.currentStreak ?? 0"
      (logoutRequested)="auth.logout()"
    >
      <sb-page-header
        title="Flashcards"
        subtitle="Generate active-recall Q&A cards automatically from your syllabus & notes, and review them on an SM-2 schedule."
      >
        <div actions class="flex flex-wrap items-center gap-2">
          <sb-secondary-button size="sm" tone="neutral" (clicked)="showCreate.set(!showCreate())">
            {{ showCreate() ? 'Close Form' : 'Create My Own' }}
          </sb-secondary-button>
          <sb-primary-button
            size="sm"
            [disabled]="subjects().length === 0"
            [loading]="generating()"
            (clicked)="generateDeck()"
          >
            Generate Flashcards
          </sb-primary-button>
        </div>
      </sb-page-header>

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

        @if (subjects().length > 0) {
          <sb-study-card title="Automatic Flashcard Generator" subtitle="Create Q&A cards from approved syllabus topics & uploaded notes">
            <div class="grid grid-cols-1 md:grid-cols-4 gap-3 items-end">
              <div>
                <label for="gen-subj" class="block text-xs font-medium mb-1">Subject</label>
                <select
                  id="gen-subj"
                  class="sb-input"
                  [ngModel]="genSubjectId()"
                  (ngModelChange)="onGenSubjectChange($event)"
                >
                  @for (s of subjects(); track s.id) {
                    <option [value]="s.id">{{ s.name }}</option>
                  }
                </select>
              </div>
              <div class="md:col-span-2">
                <label for="gen-topic" class="block text-xs font-medium mb-1">Scope (topic or entire subject)</label>
                <select
                  id="gen-topic"
                  class="sb-input"
                  [ngModel]="genTopicId()"
                  (ngModelChange)="genTopicId.set($event)"
                >
                  <option value="">All approved topics in subject (smart batch)</option>
                  @for (t of genTopics(); track t.id) {
                    <option [value]="t.id">{{ t.title }}</option>
                  }
                </select>
              </div>
              <sb-primary-button [fullWidth]="true" [loading]="generating()" (clicked)="generateDeck()">
                Generate Flashcards
              </sb-primary-button>
            </div>
          </sb-study-card>
        }

        @if (showCreate()) {
          <sb-study-card title="Create My Own Flashcard" subtitle="Optional manual active-recall card">
            <form [formGroup]="form" (ngSubmit)="createCard()" class="space-y-4">
              <div class="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <div>
                  <label for="fc-subj" class="block text-sm font-medium mb-1.5">Subject</label>
                  <select id="fc-subj" formControlName="subjectId" class="sb-input">
                    @for (s of subjects(); track s.id) {
                      <option [value]="s.id">{{ s.name }}</option>
                    }
                  </select>
                </div>
                <div>
                  <label for="fc-diff" class="block text-sm font-medium mb-1.5">Difficulty</label>
                  <select id="fc-diff" formControlName="difficulty" class="sb-input">
                    <option [ngValue]="1">Easy</option>
                    <option [ngValue]="2">Medium</option>
                    <option [ngValue]="3">Hard</option>
                  </select>
                </div>
              </div>
              <div>
                <label for="fc-front" class="block text-sm font-medium mb-1.5">Front (Question)</label>
                <textarea id="fc-front" rows="2" formControlName="frontText" class="sb-input"></textarea>
              </div>
              <div>
                <label for="fc-back" class="block text-sm font-medium mb-1.5">Back (Answer)</label>
                <textarea id="fc-back" rows="3" formControlName="backText" class="sb-input"></textarea>
              </div>
              <div class="flex justify-end gap-2">
                <sb-secondary-button size="sm" tone="neutral" (clicked)="showCreate.set(false)">Cancel</sb-secondary-button>
                <sb-primary-button type="submit" size="sm" [loading]="creating()">Save Card</sb-primary-button>
              </div>
            </form>
          </sb-study-card>
        }

        @if (loading()) {
          <sb-loading-state label="Loading your spaced repetition queue..." />
        } @else if (dueCards().length > 0) {
          @if (activeCard(); as card) {
            <sb-mascot-message
              character="vishu"
              pose="celebrating"
              expression="happy"
              size="sm"
              [message]="dueCards().length + ' card(s) due right now. Try recalling the answer before revealing.'"
            />

            <sb-study-card
              [title]="'Review Flashcards · ' + (currentIndex() + 1) + ' of ' + dueCards().length"
              [subtitle]="(card.topicTitle || 'General') + ' · ' + difficultyLabel(card.difficulty) + ' · Interval: ' + card.intervalDays + 'd'"
            >
              <div class="py-3 space-y-4">
                <p class="text-base font-semibold m-0 leading-relaxed">{{ card.frontText }}</p>

                @if (revealed()) {
                  <div
                    class="p-4 rounded-xl border text-sm leading-relaxed"
                    style="background-color: var(--sb-background); border-color: var(--sb-border);"
                  >
                    {{ card.backText }}
                  </div>

                  <div class="grid grid-cols-2 sm:grid-cols-4 gap-2.5 pt-2">
                    <sb-secondary-button tone="danger" size="sm" [disabled]="reviewing()" (clicked)="rate('AGAIN')">
                      Again (10m)
                    </sb-secondary-button>
                    <sb-secondary-button tone="coral" size="sm" [disabled]="reviewing()" (clicked)="rate('HARD')">
                      Hard
                    </sb-secondary-button>
                    <sb-secondary-button tone="lavender" size="sm" [disabled]="reviewing()" (clicked)="rate('GOOD')">
                      Good
                    </sb-secondary-button>
                    <sb-primary-button size="sm" [disabled]="reviewing()" (clicked)="rate('EASY')">
                      Easy
                    </sb-primary-button>
                  </div>
                } @else {
                  <sb-primary-button size="sm" (clicked)="revealed.set(true)">
                    Show Answer
                  </sb-primary-button>
                }
              </div>
            </sb-study-card>
          }
        } @else {
          <sb-empty-state
            title="All caught up on reviews"
            description="No flashcards are currently due. Generate flashcards from your syllabus topics or create your own."
            character="pip"
            pose="welcome"
            expression="happy"
            [actionLabel]="subjects().length > 0 ? 'Generate Flashcards' : 'Create Subject First'"
            (action)="subjects().length > 0 ? generateDeck() : go('/subjects')"
          />
        }

        @if (allCards().length > 0) {
          <sb-study-card [title]="'Deck Library (' + allCards().length + ')'" [subtitle]="dueCards().length + ' due · ' + reviewedCount() + ' reviewed'">
            <ul class="list-none m-0 p-0 divide-y" style="border-color: var(--sb-border);">
              @for (c of allCards(); track c.id) {
                <li class="py-3 flex items-start justify-between gap-4">
                  <div class="min-w-0 space-y-1">
                    <div class="flex flex-wrap items-center gap-2">
                      @if (c.topicTitle) {
                        <span
                          class="rounded-full px-2 py-0.5 text-[11px] font-medium"
                          style="background-color: var(--sb-lavender); color: var(--sb-primary-hover);"
                        >
                          {{ c.topicTitle }}
                        </span>
                      }
                      <span class="text-[11px]" style="color: var(--sb-muted);">
                        {{ difficultyLabel(c.difficulty) }} · {{ c.sourceType === 'AI' ? 'Auto' : 'Custom' }}
                      </span>
                    </div>
                    <p class="m-0 text-sm font-semibold">{{ c.frontText }}</p>
                    <p class="sb-label m-0 text-xs">{{ c.backText }}</p>
                  </div>
                  <sb-secondary-button size="sm" tone="neutral" (clicked)="removeCard(c.id)">
                    Delete
                  </sb-secondary-button>
                </li>
              }
            </ul>
          </sb-study-card>
        }
      </div>
    </sb-app-shell>
  `,
})
export class FlashcardsComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly router = inject(Router);
  private readonly api = inject(LearningApiService);
  private readonly curriculum = inject(CurriculumService);
  protected readonly auth = inject(AuthStore);

  protected readonly loading = signal(true);
  protected readonly creating = signal(false);
  protected readonly generating = signal(false);
  protected readonly reviewing = signal(false);
  protected readonly showCreate = signal(false);
  protected readonly revealed = signal(false);
  protected readonly currentIndex = signal(0);
  protected readonly statusMessage = signal('');
  protected readonly errorMessage = signal('');

  protected readonly subjects = signal<SubjectSummary[]>([]);
  protected readonly genSubjectId = signal('');
  protected readonly genTopicId = signal('');
  protected readonly genTopics = signal<TopicItem[]>([]);
  protected readonly dueCards = signal<FlashcardItem[]>([]);
  protected readonly allCards = signal<FlashcardItem[]>([]);

  protected readonly reviewedCount = computed(() =>
    this.allCards().filter((c) => c.repetition > 0).length
  );

  protected readonly activeCard = computed(() => {
    const due = this.dueCards();
    const idx = this.currentIndex();
    return idx < due.length ? due[idx] : due[0] ?? null;
  });

  protected readonly form = this.fb.nonNullable.group({
    subjectId: ['', [Validators.required]],
    difficulty: [2],
    frontText: ['', [Validators.required, Validators.maxLength(2000)]],
    backText: ['', [Validators.required, Validators.maxLength(4000)]],
  });

  async ngOnInit(): Promise<void> {
    await this.loadAll();
  }

  private async loadAll(): Promise<void> {
    this.loading.set(true);
    try {
      const [subjs, due, all] = await Promise.all([
        this.curriculum.listSubjects(),
        this.api.dueFlashcards(),
        this.api.listFlashcards(),
      ]);
      this.subjects.set(subjs);
      if (subjs.length > 0) {
        if (!this.form.controls.subjectId.value) {
          this.form.patchValue({ subjectId: subjs[0].id });
        }
        if (!this.genSubjectId()) {
          await this.onGenSubjectChange(subjs[0].id);
        }
      }
      this.dueCards.set(due);
      this.allCards.set(all);
      this.currentIndex.set(0);
      this.revealed.set(false);
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.loading.set(false);
    }
  }

  async onGenSubjectChange(subjectId: string): Promise<void> {
    this.genSubjectId.set(subjectId);
    this.genTopicId.set('');
    try {
      const detail = await this.curriculum.getSubject(subjectId);
      const flat = detail.units.flatMap((u) => u.topics);
      this.genTopics.set(flat);
    } catch {
      this.genTopics.set([]);
    }
  }

  async generateDeck(): Promise<void> {
    const subjId = this.genSubjectId();
    const topicId = this.genTopicId();
    if (!subjId && !topicId) return;

    this.generating.set(true);
    this.statusMessage.set('');
    this.errorMessage.set('');
    try {
      const created = topicId
        ? await this.api.generateFlashcards(topicId)
        : await this.api.generateFlashcardsForSubject(subjId);
      this.statusMessage.set(
        created.length > 0
          ? `Added ${created.length} unique flashcard(s) to your deck.`
          : 'No new unique cards were needed — existing cards already cover this selection.'
      );
      await this.loadAll();
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.generating.set(false);
    }
  }

  async createCard(): Promise<void> {
    this.form.markAllAsTouched();
    if (this.form.invalid) return;
    this.creating.set(true);
    this.statusMessage.set('');
    try {
      await this.api.createFlashcard(this.form.getRawValue());
      this.form.patchValue({ frontText: '', backText: '' });
      this.showCreate.set(false);
      this.statusMessage.set('Custom flashcard saved.');
      await this.loadAll();
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.creating.set(false);
    }
  }

  async rate(rating: 'AGAIN' | 'HARD' | 'GOOD' | 'EASY'): Promise<void> {
    const card = this.activeCard();
    if (!card) return;
    this.reviewing.set(true);
    try {
      await this.api.reviewFlashcard(card.id, rating);
      await this.loadAll();
      await this.auth.restoreSession();
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.reviewing.set(false);
    }
  }

  async removeCard(id: string): Promise<void> {
    try {
      await this.api.deleteFlashcard(id);
      await this.loadAll();
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    }
  }

  protected difficultyLabel(diff: number): string {
    if (diff === 1) return 'Easy';
    if (diff === 3) return 'Hard';
    return 'Medium';
  }

  protected go(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
