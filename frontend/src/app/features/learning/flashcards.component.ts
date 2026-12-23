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
import {
  FlashcardItem,
  FlashcardStatusResponse,
  LearningApiService,
} from './learning-api.service';

type DeckQueueMode = 'DUE' | 'ALL';
type LibraryStatusFilter = 'ALL' | 'DUE' | 'RETRY' | 'REVIEWED';

interface AnswerCheckResult {
  verdict: 'CORRECT' | 'PARTIAL' | 'INCORRECT';
  matchPercent: number;
  matchedTerms: string[];
  missedTerms: string[];
  suggestedRating: 'AGAIN' | 'HARD' | 'GOOD' | 'EASY';
}

const ANSWER_STOPWORDS = new Set([
  'the', 'and', 'for', 'with', 'that', 'this', 'from', 'into', 'your', 'about', 'what', 'when',
  'where', 'which', 'while', 'have', 'has', 'had', 'were', 'was', 'are', 'but', 'not', 'can',
  'will', 'would', 'should', 'could', 'also', 'than', 'then', 'them', 'they', 'their', 'there',
  'each', 'other', 'only', 'such', 'used', 'using', 'uses', 'make', 'makes', 'over', 'more',
  'most', 'some', 'very', 'between', 'through', 'because', 'after', 'before', 'both', 'been',
]);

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
        subtitle="Create flashcards from your approved topics and notes, then review them on a smart schedule."
      >
        <div actions class="flex flex-wrap items-center gap-2">
          <sb-secondary-button size="sm" tone="neutral" (clicked)="showCreate.set(!showCreate())">
            {{ showCreate() ? 'Close Form' : 'Create My Own' }}
          </sb-secondary-button>
          <sb-primary-button
            size="sm"
            [disabled]="subjects().length === 0 || !canGenerateForSelected()"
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
        @if (warningMessage()) {
          <div
            class="rounded-xl border px-4 py-2.5 text-sm"
            style="background-color: var(--sb-warning-bg); border-color: var(--sb-warning-border); color: var(--sb-warning-text);"
            role="status"
          >
            {{ warningMessage() }}
          </div>
        }
        @if (errorMessage()) {
          <div
            class="rounded-xl border px-4 py-3 text-sm flex flex-wrap items-center justify-between gap-3"
            style="background-color: var(--sb-error-bg); border-color: var(--sb-error-border); color: var(--sb-error-text);"
            role="alert"
          >
            <span>{{ errorMessage() }}</span>
            <sb-secondary-button size="sm" tone="neutral" (clicked)="reloadSelectedSubject()">
              Retry
            </sb-secondary-button>
          </div>
        }

        @if (loading()) {
          <sb-loading-state label="Loading your flashcard workspace..." />
        } @else if (loadFailed() && subjects().length === 0) {
          <sb-empty-state
            title="Could not load flashcards"
            description="The flashcard service returned an error. Check that the backend is running and click Retry."
            character="pip"
            pose="welcome"
            expression="warm"
            actionLabel="Retry"
            (action)="reloadSelectedSubject()"
          />
        } @else if (subjects().length === 0) {
          <sb-empty-state
            title="Create a subject first"
            description="Create a subject and approve its syllabus topics so flashcards stay organized per course."
            character="pip"
            pose="welcome"
            expression="happy"
            actionLabel="Create Subject First"
            (action)="go('/subjects')"
          />
        } @else {
          <!-- Compact Subject & Generator Bar -->
          <sb-study-card
            variant="soft"
            title="Subject & Flashcard Generator"
            [subtitle]="generatorSubtitle()"
          >
            <div class="space-y-4">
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
                  <label for="gen-topic" class="block text-xs font-medium mb-1">Generation scope</label>
                  <select
                    id="gen-topic"
                    class="sb-input"
                    [disabled]="genTopics().length === 0"
                    [ngModel]="genTopicId()"
                    (ngModelChange)="genTopicId.set($event)"
                  >
                    <option value="">
                      {{ uncoveredCount() > 0
                        ? 'Next uncovered approved topics (' + uncoveredCount() + ' remaining)'
                        : 'All approved topics in subject' }}
                    </option>
                    @for (t of genTopics(); track t.id) {
                      <option [value]="t.id">{{ t.title }}</option>
                    }
                  </select>
                </div>
                <sb-primary-button
                  [fullWidth]="true"
                  [disabled]="!canGenerateForSelected()"
                  [loading]="generating()"
                  (clicked)="generateDeck()"
                >
                  {{ generating() ? 'Generating...' : 'Generate Flashcards' }}
                </sb-primary-button>
              </div>

              @if (generating()) {
                <div class="space-y-1.5" role="status">
                  <div class="flex items-center justify-between text-xs" style="color: var(--sb-muted);">
                    <span>{{ generationProgressLabel() }}</span>
                    <span>Please wait</span>
                  </div>
                  <div class="w-full h-1.5 rounded-full overflow-hidden" style="background-color: var(--sb-lavender);">
                    <div class="h-full w-2/3 rounded-full animate-pulse" style="background-color: var(--sb-primary);"></div>
                  </div>
                </div>
              }

              @if (deckStatus(); as st) {
                <div class="grid grid-cols-2 sm:grid-cols-4 gap-3.5 pt-2">
                  <div class="rounded-2xl border px-4 py-3.5 shadow-[var(--sb-shadow-sm)]" style="background-color: var(--sb-surface); border-color: var(--sb-border);">
                    <p class="m-0 mb-1 text-[11px] font-medium" style="color: var(--sb-muted);">Approved Topics</p>
                    <p class="m-0 text-xl font-semibold tracking-tight">{{ st.approvedTopicCount }}</p>
                  </div>
                  <div class="rounded-2xl border px-4 py-3.5 shadow-[var(--sb-shadow-sm)]" style="background-color: var(--sb-surface); border-color: var(--sb-border);">
                    <p class="m-0 mb-1 text-[11px] font-medium" style="color: var(--sb-muted);">Total Cards</p>
                    <p class="m-0 text-xl font-semibold tracking-tight">{{ st.totalCardCount }}</p>
                  </div>
                  <div class="rounded-2xl border px-4 py-3.5 shadow-[var(--sb-shadow-sm)]" style="background-color: var(--sb-surface); border-color: var(--sb-border);">
                    <p class="m-0 mb-1 text-[11px] font-medium" style="color: var(--sb-muted);">Due Now</p>
                    <p class="m-0 text-xl font-semibold tracking-tight" [style.color]="st.dueCardCount > 0 ? 'var(--sb-primary)' : 'var(--sb-text)'">
                      {{ st.dueCardCount }}
                    </p>
                  </div>
                  <div class="rounded-2xl border px-4 py-3.5 shadow-[var(--sb-shadow-sm)]" style="background-color: var(--sb-surface); border-color: var(--sb-border);">
                    <p class="m-0 mb-1 text-[11px] font-medium" style="color: var(--sb-muted);">Reviewed</p>
                    <p class="m-0 text-xl font-semibold tracking-tight">{{ st.reviewedCardCount }} <span class="text-xs font-normal" style="color: var(--sb-muted);">({{ masteryProgressPercent() }}%)</span></p>
                  </div>
                </div>

                @if (!st.aiConfigured && st.approvedTopicCount > 0) {
                  <p class="m-0 text-xs" style="color: var(--sb-warning-text);">
                    Note: <code>GEMINI_API_KEY</code> is not configured on the backend. Generating cards creates clearly labelled starter study templates rather than AI-synthesized cards from your PDFs.
                  </p>
                } @else if (st.approvedTopicCount > 0 && st.notesDocumentCount === 0) {
                  <p class="m-0 text-xs" style="color: var(--sb-muted);">
                    No lecture notes PDFs uploaded for {{ st.subjectName }} yet — cards will draw from syllabus objectives &amp; saved lessons.
                    <button type="button" class="underline bg-transparent border-0 p-0 ml-1 cursor-pointer font-medium" style="color: var(--sb-primary);" (click)="go('/syllabus?subjectId=' + st.subjectId)">
                      Upload notes
                    </button>
                  </p>
                }
              }
            </div>
          </sb-study-card>

          @if (showCreate()) {
            <sb-study-card title="Create My Own Flashcard" subtitle="Manual active-recall card linked to your selected subject">
              <form [formGroup]="form" (ngSubmit)="createCard()" class="space-y-4">
                <div class="grid grid-cols-1 sm:grid-cols-3 gap-4">
                  <div>
                    <label for="fc-subj" class="block text-sm font-medium mb-1.5">Subject</label>
                    <select id="fc-subj" formControlName="subjectId" class="sb-input">
                      @for (s of subjects(); track s.id) {
                        <option [value]="s.id">{{ s.name }}</option>
                      }
                    </select>
                  </div>
                  <div>
                    <label for="fc-topic" class="block text-sm font-medium mb-1.5">Topic (optional)</label>
                    <select id="fc-topic" formControlName="topicId" class="sb-input">
                      <option value="">General subject card</option>
                      @for (t of genTopics(); track t.id) {
                        <option [value]="t.id">{{ t.title }}</option>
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

          <!-- Honest State-Aware Main Area -->
          @if (loadFailed()) {
            <sb-empty-state
              title="Could not load flashcards"
              description="The flashcard service returned an error. Check that the backend is running and click Retry."
              character="pip"
              pose="welcome"
              expression="warm"
              actionLabel="Retry"
              (action)="reloadSelectedSubject()"
            />
          } @else if (deckStatus()?.state === 'NO_SYLLABUS') {
            <sb-empty-state
              [title]="'No syllabus uploaded for ' + selectedSubjectName()"
              description="Upload your course syllabus PDF, extract its units and topics, and approve it to unlock automatic flashcards for each topic — or create your own manual card above."
              character="manii"
              pose="explaining"
              expression="warm"
              actionLabel="Upload Syllabus"
              (action)="go('/syllabus?subjectId=' + genSubjectId())"
            />
          } @else if (deckStatus()?.state === 'DRAFT_PENDING_APPROVAL') {
            <sb-study-card
              title="Syllabus draft waiting for approval"
              [subtitle]="'Approve your ' + selectedSubjectName() + ' draft to unlock topic-by-topic flashcards.'"
            >
              <div class="space-y-4">
                <p class="m-0 text-sm leading-relaxed" style="color: var(--sb-muted);">
                  Your syllabus for <strong>{{ selectedSubjectName() }}</strong> has been extracted as a <strong>DRAFT</strong>, so its topics are not finalized in your curriculum yet.
                  @if (deckStatus()?.draftAiSource === 'HEURISTIC_FALLBACK') {
                    Since Gemini was unavailable during extraction, reviewing the draft names first is recommended.
                  }
                </p>
                <div class="flex flex-wrap items-center gap-2.5">
                  <sb-primary-button
                    size="sm"
                    [loading]="approvingDraft()"
                    (clicked)="approvePendingDraft()"
                  >
                    Approve Syllabus Now
                  </sb-primary-button>
                  <sb-secondary-button
                    size="sm"
                    tone="lavender"
                    (clicked)="go('/syllabus?subjectId=' + genSubjectId())"
                  >
                    Review &amp; Edit Draft
                  </sb-secondary-button>
                </div>
              </div>
            </sb-study-card>
          } @else if (deckStatus()?.state === 'APPROVED_NO_CARDS' && allCards().length === 0) {
            <sb-empty-state
              [title]="'Ready to generate flashcards for ' + selectedSubjectName()"
              [description]="(deckStatus()?.approvedTopicCount ?? 0) + ' approved topic(s) found! Click Generate Flashcards to create active-recall cards from your syllabus and notes.'"
              character="vishu"
              pose="celebrating"
              expression="happy"
              actionLabel="Generate Flashcards"
              (action)="generateDeck()"
            />
          } @else if (reviewQueue().length > 0) {
            @if (activeCard(); as card) {
              <div class="flex flex-wrap items-center justify-between gap-2">
                <sb-mascot-message
                  character="vishu"
                  pose="celebrating"
                  expression="happy"
                  size="sm"
                  [message]="queueMode() === 'DUE'
                    ? dueCards().length + ' card(s) due for review. Recall the answer first before revealing.'
                    : 'Free practice mode — reviewing all ' + allCards().length + ' card(s) in ' + selectedSubjectName() + '.'"
                />
                @if (allCards().length > dueCards().length && dueCards().length > 0) {
                  <sb-secondary-button size="sm" tone="neutral" (clicked)="toggleQueueMode()">
                    {{ queueMode() === 'DUE' ? 'Practice All (' + allCards().length + ')' : 'Back to Due (' + dueCards().length + ')' }}
                  </sb-secondary-button>
                }
              </div>

              <sb-study-card
                [title]="(queueMode() === 'DUE' ? 'Review Due Card · ' : 'Practice Card · ') + (currentIndex() + 1) + ' of ' + reviewQueue().length"
                [subtitle]="(card.topicTitle || 'General') + ' · ' + difficultyLabel(card.difficulty) + ' · ' + sourceLabelDisplay(card.sourceType) + ' · Interval: ' + card.intervalDays + 'd'"
              >
                <div class="py-4 space-y-6">
                  <div class="space-y-3">
                    <p class="text-[1.2rem] font-semibold leading-[1.55] text-[var(--sb-text)]">{{ card.frontText }}</p>

                    @if (card.sourceLabel && card.sourceLabel !== card.topicTitle) {
                      <p
                        class="inline-block max-w-full rounded-xl border px-3 py-1.5 text-[11px] leading-relaxed"
                        style="background-color: var(--sb-background); border-color: var(--sb-border); color: var(--sb-muted);"
                      >
                        Source: {{ card.sourceLabel }}
                      </p>
                    }
                  </div>

                  @if (revealed()) {
                    @if (answerCheck(); as chk) {
                      <div
                        class="rounded-xl border px-4 py-3 space-y-2.5"
                        [style.background-color]="chk.verdict === 'CORRECT' ? 'var(--sb-success-bg)' : (chk.verdict === 'PARTIAL' ? 'var(--sb-warning-bg)' : 'var(--sb-error-bg)')"
                        [style.border-color]="chk.verdict === 'CORRECT' ? 'var(--sb-success-border)' : (chk.verdict === 'PARTIAL' ? 'var(--sb-warning-border)' : 'var(--sb-error-border)')"
                        [style.color]="chk.verdict === 'CORRECT' ? 'var(--sb-success-text)' : (chk.verdict === 'PARTIAL' ? 'var(--sb-warning-text)' : 'var(--sb-error-text)')"
                        role="status"
                      >
                        <div class="flex flex-wrap items-center justify-between gap-2">
                          <span class="text-sm font-semibold">
                            @if (chk.verdict === 'CORRECT') {
                              Correct match ({{ chk.matchPercent }}% key terms)
                            } @else if (chk.verdict === 'PARTIAL') {
                              Partially correct ({{ chk.matchPercent }}% key terms)
                            } @else {
                              Needs review ({{ chk.matchPercent }}% key terms)
                            }
                          </span>
                          <span class="text-xs font-medium">
                            Suggested: {{ ratingLabel(chk.suggestedRating) }}
                          </span>
                        </div>
                        @if (chk.matchedTerms.length > 0) {
                          <p class="m-0 text-xs">
                            <strong>Matched:</strong> {{ chk.matchedTerms.join(', ') }}
                          </p>
                        }
                        @if (chk.missedTerms.length > 0) {
                          <p class="m-0 text-xs">
                            <strong>Missed key terms:</strong> {{ chk.missedTerms.join(', ') }}
                          </p>
                        }
                        <p class="m-0 text-[11px] opacity-85">
                          Quick keyword check — confirm meaning against the card answer below, then pick your rating.
                        </p>
                      </div>

                      <div class="grid grid-cols-1 md:grid-cols-2 gap-3">
                        <div
                          class="p-4 rounded-xl border text-sm leading-relaxed whitespace-pre-wrap"
                          style="background-color: var(--sb-surface); border-color: var(--sb-border);"
                        >
                          <p class="m-0 mb-1.5 text-[11px] font-semibold uppercase tracking-wide" style="color: var(--sb-muted);">Your Answer</p>
                          {{ typedAnswer().trim() }}
                        </div>
                        <div
                          class="p-4 rounded-xl border text-sm leading-relaxed whitespace-pre-wrap"
                          style="background-color: var(--sb-background); border-color: var(--sb-border);"
                        >
                          <p class="m-0 mb-1.5 text-[11px] font-semibold uppercase tracking-wide" style="color: var(--sb-primary);">Flashcard Answer</p>
                          {{ card.backText }}
                        </div>
                      </div>
                    } @else {
                      <div
                        class="p-4 rounded-xl border text-sm leading-relaxed whitespace-pre-wrap"
                        style="background-color: var(--sb-background); border-color: var(--sb-border);"
                      >
                        <p class="m-0 mb-1.5 text-[11px] font-semibold uppercase tracking-wide" style="color: var(--sb-primary);">Flashcard Answer</p>
                        {{ card.backText }}
                      </div>
                    }

                    <div class="grid grid-cols-2 sm:grid-cols-4 gap-2.5">
                      <div [class.ring-2]="answerCheck()?.suggestedRating === 'AGAIN'" class="rounded-xl ring-offset-1" style="--tw-ring-color: var(--sb-error-border);">
                        <sb-secondary-button [fullWidth]="true" tone="danger" size="sm" [disabled]="reviewing()" (clicked)="rate('AGAIN')">
                          Again (10m)
                        </sb-secondary-button>
                      </div>
                      <div [class.ring-2]="answerCheck()?.suggestedRating === 'HARD'" class="rounded-xl ring-offset-1" style="--tw-ring-color: var(--sb-warning-border);">
                        <sb-secondary-button [fullWidth]="true" tone="coral" size="sm" [disabled]="reviewing()" (clicked)="rate('HARD')">
                          Difficult
                        </sb-secondary-button>
                      </div>
                      <div [class.ring-2]="answerCheck()?.suggestedRating === 'GOOD'" class="rounded-xl ring-offset-1" style="--tw-ring-color: var(--sb-primary);">
                        <sb-secondary-button [fullWidth]="true" tone="lavender" size="sm" [disabled]="reviewing()" (clicked)="rate('GOOD')">
                          Good
                        </sb-secondary-button>
                      </div>
                      <div [class.ring-2]="answerCheck()?.suggestedRating === 'EASY'" class="rounded-xl ring-offset-1" style="--tw-ring-color: var(--sb-success-border);">
                        <sb-primary-button [fullWidth]="true" size="sm" [disabled]="reviewing()" (clicked)="rate('EASY')">
                          Known (Easy)
                        </sb-primary-button>
                      </div>
                    </div>
                  } @else {
                    <div class="space-y-3">
                      <div>
                        <label for="fc-typed-answer" class="block text-xs font-medium mb-1.5" style="color: var(--sb-muted);">
                          Type your answer to check (optional)
                        </label>
                        <textarea
                          id="fc-typed-answer"
                          rows="3"
                          class="sb-input"
                          placeholder="Write your answer from memory, then click Check My Answer (or press Ctrl+Enter)..."
                          [ngModel]="typedAnswer()"
                          (ngModelChange)="typedAnswer.set($event)"
                          (keydown)="onAnswerKeydown($event)"
                        ></textarea>
                      </div>
                      <div class="flex flex-wrap items-center gap-2.5">
                        <sb-primary-button
                          size="sm"
                          [disabled]="!typedAnswer().trim()"
                          (clicked)="checkTypedAnswer()"
                        >
                          Check My Answer
                        </sb-primary-button>
                        <sb-secondary-button size="sm" tone="neutral" (clicked)="showAnswerOnly()">
                          Show Answer
                        </sb-secondary-button>
                      </div>
                    </div>
                  }

                  <div class="flex items-center justify-between pt-3 border-t" style="border-color: var(--sb-border);">
                    <sb-secondary-button
                      size="sm"
                      tone="neutral"
                      [disabled]="currentIndex() <= 0"
                      (clicked)="stepCard(-1)"
                    >
                      Previous Card
                    </sb-secondary-button>
                    <sb-secondary-button
                      size="sm"
                      tone="neutral"
                      [disabled]="reviewQueue().length <= 1"
                      (clicked)="stepCard(1)"
                    >
                      Next Card
                    </sb-secondary-button>
                  </div>
                </div>
              </sb-study-card>
            }
          } @else if (allCards().length > 0) {
            <sb-study-card
              title="All caught up on reviews"
              [subtitle]="selectedSubjectName() + ' · ' + allCards().length + ' card(s) saved, 0 currently due'"
            >
              <div class="space-y-3">
                <p class="m-0 text-sm" style="color: var(--sb-muted);">
                  You have reviewed every due card in <strong>{{ selectedSubjectName() }}</strong>.
                  @if (deckStatus()?.nextUpcomingReviewAt; as nextAt) {
                    Next scheduled review: <strong>{{ formatDateTime(nextAt) }}</strong>.
                  }
                </p>
                <div class="flex flex-wrap gap-2">
                  <sb-primary-button size="sm" (clicked)="startPracticeAll()">
                    Practice All Cards ({{ allCards().length }})
                  </sb-primary-button>
                  @if (uncoveredCount() > 0) {
                    <sb-secondary-button size="sm" tone="lavender" [loading]="generating()" (clicked)="generateDeck()">
                      Generate for {{ uncoveredCount() }} Uncovered Topic(s)
                    </sb-secondary-button>
                  }
                </div>
              </div>
            </sb-study-card>
          }

          <!-- Deck Library -->
          @if (allCards().length > 0) {
            <sb-study-card
              variant="surface"
              [title]="'Deck Library (' + filteredCards().length + ' / ' + allCards().length + ')'"
              [subtitle]="dueCards().length + ' due · ' + reviewedCount() + ' reviewed · ' + masteryProgressPercent() + '% progressed'"
            >
              <div class="mb-6 space-y-4">
                <div class="w-full h-2 rounded-full overflow-hidden" style="background-color: var(--sb-lavender);">
                  <div
                    class="h-full rounded-full transition-all duration-300"
                    style="background-color: var(--sb-primary);"
                    [style.width.%]="masteryProgressPercent()"
                  ></div>
                </div>

                <div class="flex flex-wrap gap-2">
                  @for (tab of statusTabs; track tab.key) {
                    <button
                      type="button"
                      class="rounded-full px-3.5 py-1.5 text-xs font-medium border cursor-pointer transition-colors"
                      [style.background-color]="libraryStatus() === tab.key ? 'var(--sb-lavender)' : 'var(--sb-surface)'"
                      [style.border-color]="libraryStatus() === tab.key ? 'var(--sb-primary)' : 'var(--sb-border)'"
                      [style.color]="libraryStatus() === tab.key ? 'var(--sb-primary-hover)' : 'var(--sb-text)'"
                      (click)="libraryStatus.set(tab.key)"
                    >
                      {{ tab.label }}
                    </button>
                  }
                </div>

                <div class="grid grid-cols-1 sm:grid-cols-2 gap-3.5 pb-4 border-b" style="border-color: var(--sb-border);">
                  <div>
                    <label for="fc-filter-topic" class="block text-xs font-medium mb-1.5">Filter by Topic</label>
                    <select id="fc-filter-topic" class="sb-input" [ngModel]="filterTopicTitle()" (ngModelChange)="filterTopicTitle.set($event)">
                      <option value="">All Topics</option>
                      @for (t of distinctTopicTitles(); track t) {
                        <option [value]="t">{{ t }}</option>
                      }
                    </select>
                  </div>
                  <div>
                    <label for="fc-filter-src" class="block text-xs font-medium mb-1.5">Filter by Source</label>
                    <select id="fc-filter-src" class="sb-input" [ngModel]="filterSource()" (ngModelChange)="filterSource.set($event)">
                      <option value="">All Sources</option>
                      <option value="AI">AI Generated</option>
                      <option value="TEMPLATE">Starter Template</option>
                      <option value="MANUAL">Custom</option>
                    </select>
                  </div>
                </div>
              </div>

              @if (filteredCards().length === 0) {
                <p class="text-sm m-0" style="color: var(--sb-muted);">No flashcards match the current filter.</p>
              } @else {
                <ul class="list-none m-0 p-0 divide-y" style="border-color: var(--sb-border);">
                  @for (c of filteredCards(); track c.id) {
                    <li class="py-5">
                      @if (editingCardId() === c.id) {
                        <div class="p-4 rounded-xl border space-y-3" style="background-color: var(--sb-background); border-color: var(--sb-border);">
                          <textarea rows="2" [(ngModel)]="editFront" class="sb-input" aria-label="Edit flashcard question"></textarea>
                          <textarea rows="3" [(ngModel)]="editBack" class="sb-input" aria-label="Edit flashcard answer"></textarea>
                          <div class="flex flex-wrap items-center justify-between gap-2">
                            <select [(ngModel)]="editDifficulty" class="sb-input w-36" aria-label="Edit difficulty">
                              <option [ngValue]="1">Easy</option>
                              <option [ngValue]="2">Medium</option>
                              <option [ngValue]="3">Hard</option>
                            </select>
                            <div class="flex gap-2">
                              <sb-secondary-button size="sm" tone="neutral" (clicked)="editingCardId.set(null)">Cancel</sb-secondary-button>
                              <sb-primary-button size="sm" [loading]="savingEdit()" (clicked)="saveEdit(c.id)">Save</sb-primary-button>
                            </div>
                          </div>
                        </div>
                      } @else {
                        <div class="flex flex-col sm:flex-row sm:items-start sm:justify-between gap-4">
                          <div class="min-w-0 flex-1 space-y-2.5">
                            <div class="flex flex-wrap items-center gap-2">
                              @if (c.topicTitle) {
                                <span
                                  class="rounded-full px-2.5 py-0.5 text-[11px] font-medium"
                                  style="background-color: var(--sb-lavender); color: var(--sb-primary-hover);"
                                >
                                  {{ c.topicTitle }}
                                </span>
                              }
                              <span
                                class="rounded-full px-2.5 py-0.5 text-[11px] font-medium"
                                [style.background-color]="isCardDue(c) ? 'var(--sb-warning-bg)' : 'var(--sb-mint)'"
                                [style.color]="isCardDue(c) ? 'var(--sb-warning-text)' : 'var(--sb-success-text)'"
                              >
                                {{ isCardDue(c) ? 'Due' : 'Scheduled' }}
                              </span>
                              <span class="text-[11px]" style="color: var(--sb-muted);">
                                {{ difficultyLabel(c.difficulty) }} · {{ sourceLabelDisplay(c.sourceType) }} · {{ c.repetition }} review(s)
                                @if (c.lastRating) {
                                  · Last: {{ c.lastRating }}
                                }
                              </span>
                            </div>
                            <p class="text-[0.95rem] font-semibold leading-snug text-[var(--sb-text)]">{{ c.frontText }}</p>
                            <p class="text-sm leading-[1.68]" style="color: var(--sb-muted);">{{ c.backText }}</p>
                            <p class="text-[11px] leading-relaxed" style="color: var(--sb-muted-subtle);">
                              Next review: {{ formatDateTime(c.nextReviewAt) }}
                              @if (c.sourceLabel && c.sourceLabel !== c.topicTitle) {
                                · {{ c.sourceLabel }}
                              }
                            </p>
                          </div>
                          <div class="flex items-center gap-2 shrink-0">
                            <sb-secondary-button size="sm" tone="neutral" (clicked)="startEdit(c)">
                              Edit
                            </sb-secondary-button>
                            <sb-secondary-button size="sm" tone="danger" (clicked)="removeCard(c.id)">
                              Delete
                            </sb-secondary-button>
                          </div>
                        </div>
                      }
                    </li>
                  }
                </ul>
              }
            </sb-study-card>
          }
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
  protected readonly loadFailed = signal(false);
  protected readonly creating = signal(false);
  protected readonly generating = signal(false);
  protected readonly approvingDraft = signal(false);
  protected readonly reviewing = signal(false);
  protected readonly savingEdit = signal(false);
  protected readonly showCreate = signal(false);
  protected readonly revealed = signal(false);
  protected readonly typedAnswer = signal('');
  protected readonly answerCheck = signal<AnswerCheckResult | null>(null);
  protected readonly currentIndex = signal(0);
  protected readonly queueMode = signal<DeckQueueMode>('DUE');
  protected readonly libraryStatus = signal<LibraryStatusFilter>('ALL');

  protected readonly statusMessage = signal('');
  protected readonly warningMessage = signal('');
  protected readonly errorMessage = signal('');
  protected readonly generationProgressLabel = signal('Generating flashcards...');

  protected readonly subjects = signal<SubjectSummary[]>([]);
  protected readonly genSubjectId = signal('');
  protected readonly genTopicId = signal('');
  protected readonly genTopics = signal<TopicItem[]>([]);
  protected readonly deckStatus = signal<FlashcardStatusResponse | null>(null);
  protected readonly dueCards = signal<FlashcardItem[]>([]);
  protected readonly allCards = signal<FlashcardItem[]>([]);

  protected readonly filterTopicTitle = signal('');
  protected readonly filterSource = signal('');
  protected readonly editingCardId = signal<string | null>(null);
  protected editFront = '';
  protected editBack = '';
  protected editDifficulty = 2;

  protected readonly statusTabs: Array<{ key: LibraryStatusFilter; label: string }> = [
    { key: 'ALL', label: 'All Cards' },
    { key: 'DUE', label: 'Due for Review' },
    { key: 'RETRY', label: 'Needs Retry' },
    { key: 'REVIEWED', label: 'Reviewed' },
  ];

  protected readonly selectedSubjectName = computed(() =>
    this.subjects().find((s) => s.id === this.genSubjectId())?.name ?? 'this subject'
  );

  protected readonly uncoveredCount = computed(() => this.deckStatus()?.uncoveredTopicCount ?? 0);

  protected readonly canGenerateForSelected = computed(() =>
    (this.deckStatus()?.approvedTopicCount ?? 0) > 0 || this.genTopics().length > 0
  );

  protected readonly generatorSubtitle = computed(() => {
    const st = this.deckStatus();
    if (!st) return 'Select a subject to view approved topics and generate active-recall cards.';
    if (st.state === 'NO_SYLLABUS') return 'Upload & approve a syllabus to unlock automatic generation.';
    if (st.state === 'DRAFT_PENDING_APPROVAL') return 'Pending draft found — approve it below to unlock generation.';
    return `${st.approvedTopicCount} approved topic(s) · ${st.notesDocumentCount} note PDF(s) indexed`;
  });

  protected readonly reviewQueue = computed(() =>
    this.queueMode() === 'ALL' ? this.allCards() : this.dueCards()
  );

  protected readonly distinctTopicTitles = computed(() =>
    Array.from(
      new Set(
        this.allCards()
          .map((c) => c.topicTitle)
          .filter((t): t is string => Boolean(t))
      )
    )
  );

  protected readonly filteredCards = computed(() => {
    const tFilter = this.filterTopicTitle();
    const sFilter = this.filterSource();
    const status = this.libraryStatus();
    return this.allCards().filter((c) => {
      if (tFilter && c.topicTitle !== tFilter) return false;
      if (sFilter && c.sourceType !== sFilter) return false;
      if (status === 'DUE' && !this.isCardDue(c)) return false;
      if (status === 'RETRY' && c.lastRating !== 'AGAIN' && c.lastRating !== 'HARD') return false;
      if (status === 'REVIEWED' && c.repetition === 0 && !c.reviewedAt) return false;
      return true;
    });
  });

  protected readonly reviewedCount = computed(() =>
    this.allCards().filter((c) => c.repetition > 0 || Boolean(c.reviewedAt)).length
  );

  protected readonly masteryProgressPercent = computed(() => {
    const total = this.allCards().length;
    if (total === 0) return 0;
    return Math.round((this.reviewedCount() / total) * 100);
  });

  protected readonly activeCard = computed(() => {
    const q = this.reviewQueue();
    if (q.length === 0) return null;
    const idx = this.currentIndex();
    return idx >= 0 && idx < q.length ? q[idx] : q[0];
  });

  protected readonly form = this.fb.nonNullable.group({
    subjectId: ['', [Validators.required]],
    topicId: [''],
    difficulty: [2],
    frontText: ['', [Validators.required, Validators.maxLength(2000)]],
    backText: ['', [Validators.required, Validators.maxLength(4000)]],
  });

  async ngOnInit(): Promise<void> {
    await this.initialize();
  }

  private async initialize(): Promise<void> {
    this.loading.set(true);
    this.loadFailed.set(false);
    this.errorMessage.set('');
    try {
      const subjs = await this.curriculum.listSubjects();
      this.subjects.set(subjs);
      if (subjs.length > 0) {
        const target = this.genSubjectId() && subjs.some((s) => s.id === this.genSubjectId())
          ? this.genSubjectId()
          : subjs[0].id;
        await this.loadSubjectWorkspace(target);
      }
    } catch (err) {
      this.loadFailed.set(true);
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.loading.set(false);
    }
  }

  async onGenSubjectChange(subjectId: string): Promise<void> {
    if (!subjectId) return;
    this.statusMessage.set('');
    this.warningMessage.set('');
    this.errorMessage.set('');
    this.genTopicId.set('');
    this.filterTopicTitle.set('');
    this.filterSource.set('');
    this.libraryStatus.set('ALL');
    this.queueMode.set('DUE');
    await this.loadSubjectWorkspace(subjectId);
  }

  async reloadSelectedSubject(): Promise<void> {
    const subjId = this.genSubjectId();
    if (!subjId) {
      await this.initialize();
      return;
    }
    await this.loadSubjectWorkspace(subjId);
  }

  private async loadSubjectWorkspace(subjectId: string): Promise<void> {
    this.genSubjectId.set(subjectId);
    this.form.patchValue({ subjectId, topicId: '' });
    this.loadFailed.set(false);
    try {
      const [status, detail, due, all] = await Promise.all([
        this.api.getFlashcardStatus(subjectId),
        this.curriculum.getSubject(subjectId),
        this.api.dueFlashcards(subjectId),
        this.api.listFlashcards(subjectId),
      ]);
      this.deckStatus.set(status);
      this.genTopics.set(detail.units.flatMap((u) => u.topics));
      this.dueCards.set(due);
      this.allCards.set(all);
      if (due.length === 0 && this.queueMode() === 'DUE') {
        this.currentIndex.set(0);
      } else if (this.currentIndex() >= this.reviewQueue().length) {
        this.currentIndex.set(0);
      }
      this.revealed.set(false);
      this.typedAnswer.set('');
      this.answerCheck.set(null);
    } catch (err) {
      this.loadFailed.set(true);
      this.errorMessage.set(extractApiErrorMessage(err));
      this.genTopics.set([]);
    }
  }

  async approvePendingDraft(): Promise<void> {
    const draftId = this.deckStatus()?.draftSyllabusId;
    if (!draftId) return;
    this.approvingDraft.set(true);
    this.errorMessage.set('');
    this.statusMessage.set('');
    try {
      await this.curriculum.approveSyllabus(draftId);
      await this.loadSubjectWorkspace(this.genSubjectId());
      this.statusMessage.set(`Approved syllabus for ${this.selectedSubjectName()}! You can now generate flashcards.`);
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.approvingDraft.set(false);
    }
  }

  async generateDeck(): Promise<void> {
    const subjId = this.genSubjectId();
    const topicId = this.genTopicId();
    if (!subjId && !topicId) return;

    this.generating.set(true);
    this.statusMessage.set('');
    this.warningMessage.set('');
    this.errorMessage.set('');
    this.generationProgressLabel.set(
      topicId
        ? 'Generating flashcards for selected topic...'
        : 'Generating flashcards from approved syllabus topics & notes...'
    );
    try {
      const res = topicId
        ? await this.api.generateFlashcardsWithMeta(topicId)
        : await this.api.generateFlashcardsBatch(subjId);

      if (res.warningMessage) {
        this.warningMessage.set(res.warningMessage);
      }
      if (res.created.length > 0) {
        const extra = res.uncoveredTopicsRemaining > 0
          ? ` ${res.uncoveredTopicsRemaining} more approved topic(s) remain — click Generate Flashcards again to continue.`
          : '';
        this.statusMessage.set(
          `Added ${res.created.length} unique flashcard(s) across ${res.topicsProcessed} topic(s).${extra}`
        );
      } else {
        this.statusMessage.set(
          res.uncoveredTopicsRemaining > 0
            ? `Processed ${res.topicsProcessed} topic(s); click again for ${res.uncoveredTopicsRemaining} remaining uncovered topic(s).`
            : 'No new unique cards were needed — existing cards already cover this selection.'
        );
      }
      await this.loadSubjectWorkspace(subjId);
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
    this.errorMessage.set('');
    try {
      const raw = this.form.getRawValue();
      await this.api.createFlashcard({
        subjectId: raw.subjectId,
        topicId: raw.topicId || null,
        frontText: raw.frontText,
        backText: raw.backText,
        difficulty: raw.difficulty,
      });
      this.form.patchValue({ frontText: '', backText: '' });
      this.showCreate.set(false);
      this.statusMessage.set('Custom flashcard saved.');
      await this.loadSubjectWorkspace(this.genSubjectId());
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.creating.set(false);
    }
  }

  protected startEdit(c: FlashcardItem): void {
    this.editingCardId.set(c.id);
    this.editFront = c.frontText;
    this.editBack = c.backText;
    this.editDifficulty = c.difficulty;
  }

  async saveEdit(cardId: string): Promise<void> {
    if (!this.editFront.trim() || !this.editBack.trim()) return;
    this.savingEdit.set(true);
    this.errorMessage.set('');
    try {
      await this.api.updateFlashcard(cardId, {
        frontText: this.editFront.trim(),
        backText: this.editBack.trim(),
        difficulty: this.editDifficulty,
      });
      this.editingCardId.set(null);
      this.statusMessage.set('Flashcard updated.');
      await this.loadSubjectWorkspace(this.genSubjectId());
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.savingEdit.set(false);
    }
  }

  async rate(rating: 'AGAIN' | 'HARD' | 'GOOD' | 'EASY'): Promise<void> {
    const card = this.activeCard();
    if (!card) return;
    this.reviewing.set(true);
    this.errorMessage.set('');
    try {
      const updated = await this.api.reviewFlashcard(card.id, rating);
      const when = rating === 'AGAIN'
        ? 'in 10 minutes'
        : `in ${updated.intervalDays} day(s) (${this.formatDateTime(updated.nextReviewAt)})`;
      this.statusMessage.set(`Saved review (${rating}) — next scheduled ${when}.`);
      await this.loadSubjectWorkspace(this.genSubjectId());
      await this.auth.restoreSession();
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.reviewing.set(false);
    }
  }

  protected onAnswerKeydown(event: KeyboardEvent): void {
    if ((event.ctrlKey || event.metaKey) && event.key === 'Enter' && this.typedAnswer().trim()) {
      event.preventDefault();
      this.checkTypedAnswer();
    }
  }

  protected showAnswerOnly(): void {
    this.answerCheck.set(null);
    this.revealed.set(true);
  }

  protected checkTypedAnswer(): void {
    const card = this.activeCard();
    const attempt = this.typedAnswer().trim();
    if (!card || !attempt) return;

    const normAttempt = attempt.toLowerCase().replace(/[^a-z0-9\s]/g, ' ').replace(/\s+/g, ' ').trim();
    const normExpected = card.backText.toLowerCase().replace(/[^a-z0-9\s]/g, ' ').replace(/\s+/g, ' ').trim();

    if (normAttempt === normExpected) {
      this.answerCheck.set({
        verdict: 'CORRECT',
        matchPercent: 100,
        matchedTerms: this.extractKeyTerms(card.backText).slice(0, 8),
        missedTerms: [],
        suggestedRating: 'EASY',
      });
      this.revealed.set(true);
      return;
    }

    const expectedTerms = this.extractKeyTerms(card.backText);
    const attemptTerms = new Set(this.extractKeyTerms(attempt));
    const matchedTerms: string[] = [];
    const missedTerms: string[] = [];

    for (const term of expectedTerms) {
      const matched = attemptTerms.has(term) || normAttempt.includes(term);
      if (matched) {
        matchedTerms.push(term);
      } else {
        missedTerms.push(term);
      }
    }

    const matchPercent = expectedTerms.length === 0
      ? (normExpected.includes(normAttempt) || normAttempt.includes(normExpected) ? 100 : 0)
      : Math.round((matchedTerms.length / expectedTerms.length) * 100);

    let verdict: 'CORRECT' | 'PARTIAL' | 'INCORRECT';
    let suggestedRating: 'AGAIN' | 'HARD' | 'GOOD' | 'EASY';
    if (matchPercent >= 85) {
      verdict = 'CORRECT';
      suggestedRating = 'EASY';
    } else if (matchPercent >= 65) {
      verdict = 'CORRECT';
      suggestedRating = 'GOOD';
    } else if (matchPercent >= 35) {
      verdict = 'PARTIAL';
      suggestedRating = 'HARD';
    } else {
      verdict = 'INCORRECT';
      suggestedRating = 'AGAIN';
    }

    this.answerCheck.set({
      verdict,
      matchPercent,
      matchedTerms: matchedTerms.slice(0, 8),
      missedTerms: missedTerms.slice(0, 8),
      suggestedRating,
    });
    this.revealed.set(true);
  }

  private extractKeyTerms(text: string): string[] {
    const tokens = text
      .toLowerCase()
      .replace(/[^a-z0-9\s-]/g, ' ')
      .split(/\s+/)
      .map((t) => t.replace(/^-+|-+$/g, ''))
      .filter((t) => t.length >= 3 && !ANSWER_STOPWORDS.has(t));
    return Array.from(new Set(tokens));
  }

  protected ratingLabel(rating: 'AGAIN' | 'HARD' | 'GOOD' | 'EASY'): string {
    switch (rating) {
      case 'AGAIN': return 'Again (10m)';
      case 'HARD': return 'Difficult';
      case 'GOOD': return 'Good';
      case 'EASY': return 'Known (Easy)';
    }
  }

  protected stepCard(delta: number): void {
    const q = this.reviewQueue();
    if (q.length === 0) return;
    const next = (this.currentIndex() + delta + q.length) % q.length;
    this.currentIndex.set(next);
    this.revealed.set(false);
    this.typedAnswer.set('');
    this.answerCheck.set(null);
  }

  protected startPracticeAll(): void {
    this.queueMode.set('ALL');
    this.currentIndex.set(0);
    this.revealed.set(false);
    this.typedAnswer.set('');
    this.answerCheck.set(null);
  }

  protected toggleQueueMode(): void {
    this.queueMode.set(this.queueMode() === 'DUE' ? 'ALL' : 'DUE');
    this.currentIndex.set(0);
    this.revealed.set(false);
    this.typedAnswer.set('');
    this.answerCheck.set(null);
  }

  async removeCard(id: string): Promise<void> {
    this.errorMessage.set('');
    try {
      await this.api.deleteFlashcard(id);
      this.statusMessage.set('Flashcard deleted.');
      await this.loadSubjectWorkspace(this.genSubjectId());
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    }
  }

  protected isCardDue(c: FlashcardItem): boolean {
    if (!c.nextReviewAt) return true;
    return new Date(c.nextReviewAt).getTime() <= Date.now();
  }

  protected difficultyLabel(diff: number): string {
    if (diff === 1) return 'Easy';
    if (diff === 3) return 'Hard';
    return 'Medium';
  }

  protected sourceLabelDisplay(sourceType: string): string {
    if (sourceType === 'AI') return 'AI';
    if (sourceType === 'TEMPLATE') return 'Starter Template';
    return 'Custom';
  }

  protected formatDateTime(iso: string): string {
    try {
      const d = new Date(iso);
      return d.toLocaleString(undefined, { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' });
    } catch {
      return iso;
    }
  }

  protected go(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
