import { HttpClient } from '@angular/common/http';
import { Component, ElementRef, OnDestroy, OnInit, ViewChild, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { Chart, registerables } from 'chart.js';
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
} from '../../shared/ui';
import {
  CurriculumService,
  SubjectSummary,
  TopicItem,
  UploadedDocumentSummary,
} from '../curriculum/curriculum.service';

Chart.register(...registerables);
Chart.defaults.font.family = "'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif";
Chart.defaults.color = '#2F2A3A';

interface PyqQuestionRow {
  id: string;
  topicId: string | null;
  topicTitle: string;
  questionNumber: string;
  sectionLabel: string;
  questionText: string;
  pageNumber: number;
  marks: number;
  difficulty: number;
  confidence: 'HIGH' | 'MEDIUM' | 'LOW';
  approved: boolean;
  repeatedAcrossPapers: boolean;
  sourcePaperTitle: string;
  questionType?: 'MCQ' | 'NUMERICAL' | 'SHORT_ANSWER' | 'LONG_ANSWER' | 'DESCRIPTIVE' | string;
  suspicious?: boolean;
  sourceDocumentId?: string | null;
}

interface DocumentDetailPreview {
  id: string;
  filename: string;
  docType: string;
  pageCount: number;
  pages: Array<{ pageNumber: number; text: string }>;
}

interface PracticeQuestion {
  format: string;
  topicTitle: string;
  marks: number;
  difficulty: number;
  prompt: string;
  options: string[];
  answerKey: string;
  explanation: string;
}

interface PyqTrendsResponse {
  subjectId: string;
  disclaimer: string;
  totalPapers: number;
  totalQuestions: number;
  topicFrequencies: Array<{
    topicId: string;
    topicTitle: string;
    questionCount: number;
    totalMarks: number;
    sourceDocuments: string[];
  }>;
  unitDistribution?: Array<{
    unitId: string;
    unitTitle: string;
    questionCount: number;
    totalMarks: number;
  }>;
  marksDistribution?: Array<{
    label: string;
    questionCount: number;
  }>;
  questions: PyqQuestionRow[];
}

@Component({
  selector: 'app-pyq-analyzer',
  standalone: true,
  imports: [
    FormsModule,
    AppShellComponent,
    PageHeaderComponent,
    StudyCardComponent,
    PrimaryButtonComponent,
    SecondaryButtonComponent,
    EmptyStateComponent,
    LoadingStateComponent,
  ],
  template: `
    <sb-app-shell
      pageTitle="PYQ Analyzer"
      [displayName]="auth.user()?.displayName || 'Student'"
      [examGoal]="auth.user()?.examGoal || ''"
      [xp]="auth.user()?.xp ?? 0"
      [streak]="auth.user()?.currentStreak ?? 0"
      (logoutRequested)="auth.logout()"
    >
      <sb-page-header
        title="PYQ Analyzer"
        subtitle="Upload past question papers, extract complete questions with marks & subparts, review topic mappings, and inspect historical frequency."
      />

      @if (loading()) {
        <sb-loading-state label="Loading PYQ trends..." />
      } @else if (subjects().length === 0) {
        <sb-empty-state
          title="Create a subject first"
          description="Create a subject so past question papers and recurring topic charts stay organized per course."
          character="manii"
          pose="explaining"
          expression="warm"
          actionLabel="Go to Subjects"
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

          <sb-study-card variant="soft" title="Upload or Select Past Paper" subtitle="Extracts complete numbered questions, marks, and syllabus topic links">
            <div class="grid grid-cols-1 md:grid-cols-12 gap-4 items-end">
              <div class="md:col-span-4">
                <label for="pyq-subj" class="block text-xs font-medium mb-1">Subject</label>
                <select
                  id="pyq-subj"
                  class="sb-input"
                  [ngModel]="selectedSubjectId()"
                  (ngModelChange)="onSubjectChange($event)"
                >
                  @for (s of subjects(); track s.id) {
                    <option [value]="s.id">{{ s.name }}</option>
                  }
                </select>
              </div>

              <div class="md:col-span-5">
                <label for="pyq-doc" class="block text-xs font-medium mb-1">Uploaded PDF</label>
                <select
                  id="pyq-doc"
                  class="sb-input"
                  [(ngModel)]="selectedDocumentId"
                >
                  <option value="">-- Select an uploaded PDF --</option>
                  @for (d of documents(); track d.id) {
                    <option [value]="d.id">{{ d.filename }} ({{ d.docType }})</option>
                  }
                </select>
              </div>

              <div class="md:col-span-3">
                <label for="pyq-year" class="block text-xs font-medium mb-1">Exam year</label>
                <input
                  id="pyq-year"
                  type="number"
                  min="1990"
                  max="2035"
                  [(ngModel)]="examYear"
                  placeholder="2025"
                  class="sb-input"
                />
              </div>

              <div class="md:col-span-9">
                <label for="pyq-upload" class="block text-xs font-medium mb-1">Or upload new PYQ PDF</label>
                <input
                  id="pyq-upload"
                  type="file"
                  accept="application/pdf,.pdf"
                  class="w-full text-xs"
                  (change)="onFileSelected($event)"
                />
              </div>

              <div class="md:col-span-3">
                <sb-primary-button
                  [fullWidth]="true"
                  [disabled]="!selectedDocumentId && !newPyqFile()"
                  [loading]="analyzing()"
                  (clicked)="uploadAndAnalyze()"
                >
                  {{ newPyqFile() ? 'Upload & Extract' : 'Extract PYQs' }}
                </sb-primary-button>
              </div>
            </div>
          </sb-study-card>

          @if (trends(); as tr) {
            <div
              class="rounded-xl border px-4 py-2.5 text-xs"
              style="background-color: var(--sb-info-bg); border-color: var(--sb-info-border); color: var(--sb-info-text);"
            >
              {{ tr.disclaimer }}
            </div>

            @if (tr.totalQuestions === 0) {
              <sb-empty-state
                title="No PYQ questions extracted yet"
                description="Upload a previous-year question paper PDF above to extract complete numbered questions and map historical frequency."
                character="pip"
                pose="welcome"
                expression="happy"
              />
            } @else {
              <div class="grid grid-cols-1 lg:grid-cols-2 gap-6">
                <sb-study-card variant="flat" title="Historical Topic Frequency" [subtitle]="tr.totalPapers + ' paper(s) · ' + tr.totalQuestions + ' questions'">
                  <div class="h-64">
                    <canvas #freqCanvas></canvas>
                  </div>
                </sb-study-card>

                <sb-study-card variant="flat" title="Recurring Topic Summary" subtitle="Historical frequency across uploaded papers">
                  @if (tr.topicFrequencies.length === 0) {
                    <p class="text-sm m-0" style="color: var(--sb-muted);">
                      Approve your syllabus topics and assign low-confidence questions below to see topic trends.
                    </p>
                  } @else {
                    <ul class="list-none m-0 p-0 divide-y text-sm" style="border-color: var(--sb-border);">
                      @for (tf of tr.topicFrequencies.slice(0, 6); track tf.topicId) {
                        <li class="py-3.5 flex items-center justify-between gap-4">
                          <div class="min-w-0 space-y-1">
                            <p class="m-0 font-medium leading-snug truncate">{{ tf.topicTitle }}</p>
                            <p class="sb-label m-0 text-xs leading-snug">{{ tf.sourceDocuments.join(', ') }}</p>
                          </div>
                          <span class="rounded-full px-2.5 py-1 text-xs font-semibold shrink-0" style="background-color: var(--sb-lavender); color: var(--sb-primary-hover);">
                            {{ tf.questionCount }} Qs · {{ tf.totalMarks }}m
                          </span>
                        </li>
                      }
                    </ul>
                  }
                </sb-study-card>
              </div>

              @if ((tr.unitDistribution && tr.unitDistribution.length > 0) || (tr.marksDistribution && tr.marksDistribution.length > 0)) {
                <div class="grid grid-cols-1 lg:grid-cols-2 gap-6">
                  @if (tr.unitDistribution && tr.unitDistribution.length > 0) {
                    <sb-study-card variant="surface" title="Unit-Wise Distribution" subtitle="Question count & total marks per approved syllabus unit">
                      <ul class="list-none m-0 p-0 divide-y text-sm" style="border-color: var(--sb-border);">
                        @for (ud of tr.unitDistribution; track ud.unitId) {
                          <li class="py-3 flex items-center justify-between gap-4">
                            <span class="font-medium leading-snug truncate">{{ ud.unitTitle }}</span>
                            <span class="rounded-full px-2.5 py-0.5 text-xs font-semibold shrink-0" style="background-color: var(--sb-lavender); color: var(--sb-primary-hover);">
                              {{ ud.questionCount }} Qs · {{ ud.totalMarks }}m
                            </span>
                          </li>
                        }
                      </ul>
                    </sb-study-card>
                  }
                  @if (tr.marksDistribution && tr.marksDistribution.length > 0) {
                    <sb-study-card variant="surface" title="Marks Allocation Breakdown" subtitle="Short, medium, and long-answer question counts">
                      <ul class="list-none m-0 p-0 divide-y text-sm" style="border-color: var(--sb-border);">
                        @for (mb of tr.marksDistribution; track mb.label) {
                          <li class="py-3 flex items-center justify-between gap-4">
                            <span class="font-medium">{{ mb.label }}</span>
                            <span class="rounded-full px-2.5 py-0.5 text-xs font-semibold" style="background-color: var(--sb-surface-muted); color: var(--sb-text);">{{ mb.questionCount }} question(s)</span>
                          </li>
                        }
                      </ul>
                    </sb-study-card>
                  }
                </div>
              }

              <sb-study-card variant="soft" title="Exam-Oriented Practice Generator" subtitle="Generate syllabus-aligned MCQs, short answers, long answers, or scenarios with answer keys">
                <div class="grid grid-cols-1 sm:grid-cols-4 gap-3 items-end">
                  <div class="sm:col-span-2">
                    <label for="pg-topic" class="block text-xs font-medium mb-1">Approved topic</label>
                    <select id="pg-topic" class="sb-input" [(ngModel)]="practiceTopicId">
                      @for (t of subjectTopics(); track t.id) {
                        <option [value]="t.id">{{ t.title }}</option>
                      }
                    </select>
                  </div>
                  <div>
                    <label for="pg-fmt" class="block text-xs font-medium mb-1">Format</label>
                    <select id="pg-fmt" class="sb-input" [(ngModel)]="practiceFormat">
                      <option value="MCQ">MCQ</option>
                      <option value="SHORT_ANSWER">Short Answer</option>
                      <option value="LONG_ANSWER">Long Answer</option>
                      <option value="APPLICATION">Application</option>
                      <option value="SCENARIO">Scenario</option>
                    </select>
                  </div>
                  <sb-primary-button
                    size="sm"
                    [fullWidth]="true"
                    [disabled]="subjectTopics().length === 0"
                    [loading]="generatingPractice()"
                    (clicked)="generatePractice()"
                  >
                    Generate Set
                  </sb-primary-button>
                </div>

                @if (practiceQuestions().length > 0) {
                  <ul class="list-none m-0 p-0 mt-5 pt-4 border-t divide-y space-y-3" style="border-color: var(--sb-border);">
                    @for (pq of practiceQuestions(); track $index) {
                      <li class="pt-3 space-y-2 text-sm">
                        <div class="flex flex-wrap items-center gap-2 text-xs">
                          <span class="rounded-md px-2 py-0.5 font-semibold" style="background-color: var(--sb-lavender); color: var(--sb-primary-hover);">
                            {{ pq.format.replace('_', ' ') }}
                          </span>
                          <span class="rounded-full px-2 py-0.5 border" style="border-color: var(--sb-border);">{{ pq.marks }} marks</span>
                          <span class="sb-label">{{ pq.topicTitle }}</span>
                        </div>
                        <p class="m-0 font-medium leading-relaxed">{{ pq.prompt }}</p>
                        @if (pq.options.length > 0) {
                          <ul class="m-0 pl-5 text-xs space-y-0.5" style="color: var(--sb-muted);">
                            @for (opt of pq.options; track opt) {
                              <li>{{ opt }}</li>
                            }
                          </ul>
                        }
                        <details class="text-xs">
                          <summary class="cursor-pointer font-semibold" style="color: var(--sb-primary);">Show answer key &amp; explanation</summary>
                          <p class="m-0 mt-1.5"><strong>Answer:</strong> {{ pq.answerKey }}</p>
                          @if (pq.explanation) {
                            <p class="m-0 mt-1" style="color: var(--sb-muted);">{{ pq.explanation }}</p>
                          }
                        </details>
                      </li>
                    }
                  </ul>
                }
              </sb-study-card>

              <sb-study-card variant="surface" title="Extracted Questions" subtitle="Search, filter by topic/marks/type, merge or split fragments, remove duplicates, and approve mappings">
                <div class="space-y-4 mb-6 pb-5 border-b" style="border-color: var(--sb-border);">
                  <div class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3.5">
                    <div>
                      <label for="f-search" class="block text-xs font-medium mb-1.5">Search Questions</label>
                      <input
                        id="f-search"
                        type="search"
                        class="sb-input"
                        placeholder="Keyword or Q. number..."
                        [ngModel]="filterQuery()"
                        (ngModelChange)="filterQuery.set($event)"
                      />
                    </div>
                    <div>
                      <label for="f-topic" class="block text-xs font-medium mb-1.5">Filter by Topic</label>
                      <select id="f-topic" class="sb-input" [ngModel]="filterTopic()" (ngModelChange)="filterTopic.set($event)">
                        <option value="">All Topics</option>
                        @for (t of subjectTopics(); track t.id) {
                          <option [value]="t.id">{{ t.title }}</option>
                        }
                      </select>
                    </div>
                    <div>
                      <label for="f-type" class="block text-xs font-medium mb-1.5">Question Type</label>
                      <select id="f-type" class="sb-input" [ngModel]="filterType()" (ngModelChange)="filterType.set($event)">
                        <option value="">All Types</option>
                        <option value="MCQ">MCQ</option>
                        <option value="NUMERICAL">Numerical</option>
                        <option value="SHORT_ANSWER">Short Answer</option>
                        <option value="LONG_ANSWER">Long Answer</option>
                        <option value="DESCRIPTIVE">Descriptive</option>
                      </select>
                    </div>
                    <div>
                      <label for="f-marks" class="block text-xs font-medium mb-1.5">Minimum Marks</label>
                      <select id="f-marks" class="sb-input" [ngModel]="filterMinMarks()" (ngModelChange)="filterMinMarks.set(+$event)">
                        <option [value]="0">Any marks</option>
                        <option [value]="5">5+ marks</option>
                        <option [value]="8">8+ marks</option>
                        <option [value]="10">10+ marks</option>
                      </select>
                    </div>
                  </div>

                  <div class="flex flex-wrap items-center justify-between gap-3 pt-1">
                    <label class="inline-flex items-center gap-2 text-xs font-medium cursor-pointer" style="color: var(--sb-muted);">
                      <input type="checkbox" [ngModel]="onlyNeedsReview()" (ngModelChange)="onlyNeedsReview.set($event)" />
                      <span>Show low-confidence / suspicious / unapproved only</span>
                    </label>
                    <div class="flex flex-wrap items-center gap-2">
                      @if (selectedForMerge().length === 2) {
                        <sb-secondary-button size="sm" tone="lavender" [loading]="bulkWorking()" (clicked)="mergeSelected()">
                          Merge Selected (2)
                        </sb-secondary-button>
                      }
                      <sb-secondary-button size="sm" tone="neutral" [loading]="bulkWorking()" (clicked)="deduplicateQuestions()">
                        Remove Duplicates
                      </sb-secondary-button>
                      <sb-primary-button size="sm" [loading]="bulkWorking()" (clicked)="bulkApprove()">
                        Bulk Approve Visible
                      </sb-primary-button>
                    </div>
                  </div>
                </div>

                @if (filteredQuestions().length === 0) {
                  <p class="text-sm m-0" style="color: var(--sb-muted);">No questions match the current filter.</p>
                } @else {
                  <ul class="list-none m-0 p-0 divide-y" style="border-color: var(--sb-border);">
                    @for (q of filteredQuestions(); track q.id) {
                      <li class="py-5 space-y-3">
                        @if (editingId() === q.id) {
                          <div class="p-4 rounded-xl border space-y-3" style="background-color: var(--sb-background); border-color: var(--sb-border);">
                            <div class="grid grid-cols-1 sm:grid-cols-3 gap-2">
                              <input type="text" [(ngModel)]="editNum" placeholder="Q. No (e.g., Q1(a))" class="sb-input" />
                              <input type="text" [(ngModel)]="editSection" placeholder="Section (e.g., Section A)" class="sb-input" />
                              <input type="number" min="1" max="100" [(ngModel)]="editMarks" placeholder="Marks" class="sb-input" />
                            </div>
                            <textarea rows="3" [(ngModel)]="editText" class="sb-input"></textarea>
                            <div>
                              <label class="block text-xs font-medium mb-1">Mapped Syllabus Topic</label>
                              <select [(ngModel)]="editTopicId" class="sb-input">
                                <option value="">Unmapped</option>
                                @for (t of subjectTopics(); track t.id) {
                                  <option [value]="t.id">{{ t.title }}</option>
                                }
                              </select>
                            </div>
                            <div class="flex justify-end gap-2">
                              <sb-secondary-button size="sm" tone="neutral" (clicked)="editingId.set(null)">Cancel</sb-secondary-button>
                              <sb-primary-button size="sm" [loading]="savingEdit()" (clicked)="saveEdit(q.id)">Save &amp; Approve</sb-primary-button>
                            </div>
                          </div>
                        } @else if (splittingId() === q.id) {
                          <div class="p-4 rounded-xl border space-y-3" style="background-color: var(--sb-background); border-color: var(--sb-border);">
                            <p class="text-xs font-semibold" style="color: var(--sb-primary);">Split Combined Question into Two</p>
                            <div>
                              <label class="block text-xs font-medium mb-1">First question</label>
                              <textarea rows="2" [(ngModel)]="splitFirstText" class="sb-input"></textarea>
                            </div>
                            <div>
                              <label class="block text-xs font-medium mb-1">Second question</label>
                              <textarea rows="2" [(ngModel)]="splitSecondText" class="sb-input"></textarea>
                            </div>
                            <div class="flex justify-end gap-2">
                              <sb-secondary-button size="sm" tone="neutral" (clicked)="splittingId.set(null)">Cancel</sb-secondary-button>
                              <sb-primary-button size="sm" [loading]="bulkWorking()" (clicked)="confirmSplit(q.id)">Split Question</sb-primary-button>
                            </div>
                          </div>
                        } @else {
                          <div class="flex flex-col md:flex-row md:items-start md:justify-between gap-4">
                            <div class="flex items-start gap-3 flex-1 min-w-0">
                              <input
                                type="checkbox"
                                class="mt-1.5 shrink-0"
                                [checked]="isSelectedForMerge(q.id)"
                                [disabled]="!isSelectedForMerge(q.id) && selectedForMerge().length >= 2"
                                (change)="toggleMergeSelect(q.id)"
                                [attr.aria-label]="'Select question ' + (q.questionNumber || q.id) + ' to merge'"
                                title="Select 2 questions to merge"
                              />
                              <div class="flex-1 min-w-0 space-y-2.5">
                                <div class="flex flex-wrap items-center gap-2 text-xs">
                                  @if (q.questionNumber) {
                                    <span class="rounded-md px-2.5 py-0.5 font-semibold" style="background-color: var(--sb-lavender); color: var(--sb-primary-hover);">
                                      {{ q.questionNumber }}
                                    </span>
                                  }
                                  @if (q.sectionLabel) {
                                    <span class="text-xs font-medium" style="color: var(--sb-muted);">{{ q.sectionLabel }}</span>
                                  }
                                  @if (q.questionType) {
                                    <span class="rounded-md px-2.5 py-0.5 font-medium" style="background-color: var(--sb-background); color: var(--sb-text);">
                                      {{ q.questionType.replace('_', ' ') }}
                                    </span>
                                  }
                                  <span class="rounded-full px-2.5 py-0.5 font-medium border" style="background-color: var(--sb-background); border-color: var(--sb-border);">
                                    {{ q.marks }} marks
                                  </span>
                                  @if (q.suspicious) {
                                    <span class="rounded-full px-2.5 py-0.5 font-semibold" style="background-color: var(--sb-error-bg); color: var(--sb-error-text);">
                                      Oversized / High-Mark Warning
                                    </span>
                                  }
                                  @if (q.confidence === 'LOW' || !q.topicId) {
                                    <span class="rounded-full px-2.5 py-0.5 font-medium" style="background-color: var(--sb-warning-bg); color: var(--sb-warning-text);">
                                      Needs Review
                                    </span>
                                  } @else if (q.approved) {
                                    <span class="rounded-full px-2.5 py-0.5 font-medium" style="background-color: var(--sb-mint); color: var(--sb-success-text);">
                                      Approved
                                    </span>
                                  }
                                  @if (q.repeatedAcrossPapers) {
                                    <span class="rounded-full px-2.5 py-0.5 font-medium" style="background-color: var(--sb-lavender); color: var(--sb-primary);">
                                      Repeated
                                    </span>
                                  }
                                </div>
                                <p class="text-[0.935rem] font-medium leading-[1.7] break-words text-[var(--sb-text)]">{{ q.questionText }}</p>
                                <p class="sb-label text-xs leading-relaxed">
                                  Topic: {{ q.topicTitle }} · {{ q.sourcePaperTitle }} (p. {{ q.pageNumber }})
                                  @if (q.sourceDocumentId) {
                                    <button
                                      type="button"
                                      class="ml-2 underline bg-transparent border-0 p-0 cursor-pointer font-medium"
                                      style="color: var(--sb-primary);"
                                      (click)="openSourcePage(q.sourceDocumentId, q.pageNumber)"
                                    >
                                      View Source Page
                                    </button>
                                  }
                                </p>
                              </div>
                            </div>

                            <div class="flex flex-wrap items-center gap-1.5 shrink-0 pl-7 md:pl-0">
                              @if (!q.approved) {
                                <sb-secondary-button size="sm" tone="lavender" (clicked)="approveQuestion(q.id)">
                                  Approve
                                </sb-secondary-button>
                              }
                              <sb-secondary-button size="sm" tone="neutral" (clicked)="startSplit(q)">
                                Split
                              </sb-secondary-button>
                              <sb-secondary-button size="sm" tone="neutral" (clicked)="startEdit(q)">
                                Edit
                              </sb-secondary-button>
                              <sb-secondary-button size="sm" tone="danger" (clicked)="deleteQuestion(q.id)">
                                Remove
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
      }

      @if (sourcePreview(); as preview) {
        <div
          class="fixed inset-0 z-50 flex items-center justify-center p-4"
          style="background-color: rgba(57, 51, 68, 0.45);"
          role="dialog"
          aria-modal="true"
          aria-label="Source PDF page preview"
          (click)="sourcePreview.set(null)"
        >
          <div
            class="w-full max-w-2xl max-h-[80vh] rounded-2xl border flex flex-col overflow-hidden shadow-xl"
            style="background-color: var(--sb-surface); border-color: var(--sb-border);"
            (click)="$event.stopPropagation()"
          >
            <div class="px-5 py-3.5 border-b flex items-center justify-between gap-3" style="border-color: var(--sb-border);">
              <div class="min-w-0">
                <p class="m-0 text-sm font-semibold truncate">{{ preview.filename }}</p>
                <p class="sb-label m-0 text-xs">Page {{ previewPage() }} of {{ preview.pageCount }}</p>
              </div>
              <div class="flex items-center gap-2">
                <sb-secondary-button size="sm" tone="neutral" [disabled]="previewPage() <= 1" (clicked)="changePreviewPage(-1)">Prev</sb-secondary-button>
                <sb-secondary-button size="sm" tone="neutral" [disabled]="previewPage() >= preview.pageCount" (clicked)="changePreviewPage(1)">Next</sb-secondary-button>
                <sb-secondary-button size="sm" tone="neutral" (clicked)="sourcePreview.set(null)">Close</sb-secondary-button>
              </div>
            </div>
            <div class="p-5 overflow-y-auto text-sm whitespace-pre-wrap leading-relaxed" style="color: var(--sb-text);">
              {{ activePreviewText() }}
            </div>
          </div>
        </div>
      }
    </sb-app-shell>
  `,
})
export class PyqAnalyzerComponent implements OnInit, OnDestroy {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly curriculum = inject(CurriculumService);
  protected readonly auth = inject(AuthStore);

  @ViewChild('freqCanvas') private freqCanvas?: ElementRef<HTMLCanvasElement>;
  private chart: Chart | null = null;

  protected readonly loading = signal(true);
  protected readonly analyzing = signal(false);
  protected readonly savingEdit = signal(false);
  protected readonly statusMessage = signal('');
  protected readonly errorMessage = signal('');
  protected readonly subjects = signal<SubjectSummary[]>([]);
  protected readonly subjectTopics = signal<TopicItem[]>([]);
  protected readonly selectedSubjectId = signal('');
  protected readonly documents = signal<UploadedDocumentSummary[]>([]);
  protected readonly trends = signal<PyqTrendsResponse | null>(null);
  protected readonly newPyqFile = signal<File | null>(null);

  protected readonly filterQuery = signal('');
  protected readonly filterTopic = signal('');
  protected readonly filterType = signal('');
  protected readonly filterMinMarks = signal(0);
  protected readonly onlyNeedsReview = signal(false);

  protected readonly editingId = signal<string | null>(null);
  protected readonly splittingId = signal<string | null>(null);
  protected readonly bulkWorking = signal(false);
  protected readonly selectedForMerge = signal<string[]>([]);
  protected readonly sourcePreview = signal<DocumentDetailPreview | null>(null);
  protected readonly previewPage = signal(1);
  protected readonly generatingPractice = signal(false);
  protected readonly practiceQuestions = signal<PracticeQuestion[]>([]);
  protected editNum = '';
  protected editSection = '';
  protected editMarks = 5;
  protected editText = '';
  protected editTopicId = '';
  protected splitFirstText = '';
  protected splitSecondText = '';
  protected examYear: number | null = null;
  protected practiceTopicId = '';
  protected practiceFormat = 'SHORT_ANSWER';

  protected selectedDocumentId = '';

  protected readonly activePreviewText = computed(() => {
    const preview = this.sourcePreview();
    if (!preview) return '';
    const page = preview.pages.find((p) => p.pageNumber === this.previewPage());
    return page?.text || 'No extracted text available for this page.';
  });

  protected readonly filteredQuestions = computed(() => {
    const tr = this.trends();
    if (!tr) return [];
    const qText = this.filterQuery().trim().toLowerCase();
    const tId = this.filterTopic();
    const qType = this.filterType();
    const minM = this.filterMinMarks();
    const reviewOnly = this.onlyNeedsReview();

    return tr.questions.filter((q) => {
      if (qText) {
        const hay = `${q.questionNumber ?? ''} ${q.questionText ?? ''} ${q.topicTitle ?? ''} ${q.sourcePaperTitle ?? ''}`.toLowerCase();
        if (!hay.includes(qText)) return false;
      }
      if (tId && q.topicId !== tId) return false;
      if (qType && (q.questionType ?? '').toUpperCase() !== qType) return false;
      if (minM > 0 && q.marks < minM) return false;
      if (reviewOnly && q.approved && q.confidence !== 'LOW' && q.topicId && !q.suspicious) return false;
      return true;
    });
  });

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

  ngOnDestroy(): void {
    this.chart?.destroy();
  }

  async onSubjectChange(subjectId: string): Promise<void> {
    this.selectedSubjectId.set(subjectId);
    const [docs, tr, detail] = await Promise.all([
      this.curriculum.listDocuments(subjectId),
      firstValueFrom(this.http.get<PyqTrendsResponse>(`/api/pyq/subjects/${subjectId}/trends`)),
      this.curriculum.getSubject(subjectId),
    ]);
    this.documents.set(docs);
    const flatTopics = detail.units.flatMap((u) => u.topics);
    this.subjectTopics.set(flatTopics);
    if (flatTopics.length > 0 && !flatTopics.some((t) => t.id === this.practiceTopicId)) {
      this.practiceTopicId = flatTopics[0].id;
    }
    const pyqDoc = docs.find((d) => d.docType === 'PYQ') ?? docs[0];
    this.selectedDocumentId = pyqDoc?.id ?? '';
    this.trends.set(tr);
    queueMicrotask(() => this.renderChart(tr));
  }

  protected onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.newPyqFile.set(input.files?.[0] ?? null);
  }

  async uploadAndAnalyze(): Promise<void> {
    const subjId = this.selectedSubjectId();
    if (!subjId) return;

    this.analyzing.set(true);
    this.errorMessage.set('');
    this.statusMessage.set('');
    try {
      let docId = this.selectedDocumentId;
      const file = this.newPyqFile();
      if (file) {
        const uploaded = await this.curriculum.uploadPdf(subjId, 'PYQ', file);
        docId = uploaded.id;
        this.newPyqFile.set(null);
      }
      if (!docId) return;

      await this.auth.ensureCsrfCookie();
      const tr = await firstValueFrom(
        this.http.post<PyqTrendsResponse>('/api/pyq/analyze', {
          subjectId: subjId,
          documentId: docId,
          examYear: this.examYear || null,
        })
      );
      this.trends.set(tr);
      this.documents.set(await this.curriculum.listDocuments(subjId));
      this.selectedDocumentId = docId;
      this.statusMessage.set(`Extracted ${tr.totalQuestions} question(s) across ${tr.totalPapers} paper(s).`);
      queueMicrotask(() => this.renderChart(tr));
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.analyzing.set(false);
    }
  }

  protected startEdit(q: PyqQuestionRow): void {
    this.editingId.set(q.id);
    this.editNum = q.questionNumber ?? '';
    this.editSection = q.sectionLabel ?? '';
    this.editMarks = q.marks;
    this.editText = q.questionText;
    this.editTopicId = q.topicId ?? '';
  }

  async saveEdit(questionId: string): Promise<void> {
    this.savingEdit.set(true);
    this.errorMessage.set('');
    try {
      await this.auth.ensureCsrfCookie();
      await firstValueFrom(
        this.http.put(`/api/pyq/questions/${questionId}`, {
          questionNumber: this.editNum,
          sectionLabel: this.editSection,
          questionText: this.editText,
          topicId: this.editTopicId || null,
          marks: this.editMarks,
          approved: true,
        })
      );
      this.editingId.set(null);
      await this.onSubjectChange(this.selectedSubjectId());
      this.statusMessage.set('Question updated and approved.');
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.savingEdit.set(false);
    }
  }

  async approveQuestion(questionId: string): Promise<void> {
    try {
      await this.auth.ensureCsrfCookie();
      await firstValueFrom(this.http.post(`/api/pyq/questions/${questionId}/approve`, {}));
      await this.onSubjectChange(this.selectedSubjectId());
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    }
  }

  async deleteQuestion(questionId: string): Promise<void> {
    try {
      await this.auth.ensureCsrfCookie();
      await firstValueFrom(this.http.delete(`/api/pyq/questions/${questionId}`));
      this.selectedForMerge.update((ids) => ids.filter((id) => id !== questionId));
      await this.onSubjectChange(this.selectedSubjectId());
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    }
  }

  protected isSelectedForMerge(questionId: string): boolean {
    return this.selectedForMerge().includes(questionId);
  }

  protected toggleMergeSelect(questionId: string): void {
    this.selectedForMerge.update((ids) => {
      if (ids.includes(questionId)) {
        return ids.filter((id) => id !== questionId);
      }
      if (ids.length >= 2) return ids;
      return [...ids, questionId];
    });
  }

  protected startSplit(q: PyqQuestionRow): void {
    this.editingId.set(null);
    this.splittingId.set(q.id);
    const midpoint = Math.floor(q.questionText.length / 2);
    const breakIdx = q.questionText.indexOf('?', Math.max(0, midpoint - 60));
    const cut = breakIdx > 0 && breakIdx < q.questionText.length - 5 ? breakIdx + 1 : midpoint;
    this.splitFirstText = q.questionText.slice(0, cut).trim();
    this.splitSecondText = q.questionText.slice(cut).trim();
  }

  async confirmSplit(questionId: string): Promise<void> {
    if (!this.splitFirstText.trim() || !this.splitSecondText.trim()) return;
    this.bulkWorking.set(true);
    this.errorMessage.set('');
    try {
      await this.auth.ensureCsrfCookie();
      await firstValueFrom(
        this.http.post(`/api/pyq/questions/${questionId}/split`, {
          firstText: this.splitFirstText.trim(),
          secondText: this.splitSecondText.trim(),
        })
      );
      this.splittingId.set(null);
      await this.onSubjectChange(this.selectedSubjectId());
      this.statusMessage.set('Question split into two separate questions.');
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.bulkWorking.set(false);
    }
  }

  async mergeSelected(): Promise<void> {
    const ids = this.selectedForMerge();
    if (ids.length !== 2) return;
    this.bulkWorking.set(true);
    this.errorMessage.set('');
    try {
      await this.auth.ensureCsrfCookie();
      await firstValueFrom(
        this.http.post('/api/pyq/questions/merge', {
          primaryId: ids[0],
          secondaryId: ids[1],
        })
      );
      this.selectedForMerge.set([]);
      await this.onSubjectChange(this.selectedSubjectId());
      this.statusMessage.set('Selected questions merged.');
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.bulkWorking.set(false);
    }
  }

  async bulkApprove(): Promise<void> {
    const subjId = this.selectedSubjectId();
    const visibleIds = this.filteredQuestions().map((q) => q.id);
    if (!subjId || visibleIds.length === 0) return;
    this.bulkWorking.set(true);
    this.errorMessage.set('');
    try {
      await this.auth.ensureCsrfCookie();
      const res = await firstValueFrom(
        this.http.post<{ approvedCount: number }>(`/api/pyq/subjects/${subjId}/approve-bulk`, {
          questionIds: visibleIds,
        })
      );
      await this.onSubjectChange(subjId);
      this.statusMessage.set(`Approved ${res.approvedCount} question(s).`);
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.bulkWorking.set(false);
    }
  }

  async deduplicateQuestions(): Promise<void> {
    const subjId = this.selectedSubjectId();
    if (!subjId) return;
    this.bulkWorking.set(true);
    this.errorMessage.set('');
    try {
      await this.auth.ensureCsrfCookie();
      const res = await firstValueFrom(
        this.http.post<{ removedCount: number }>(`/api/pyq/subjects/${subjId}/deduplicate`, {})
      );
      this.selectedForMerge.set([]);
      await this.onSubjectChange(subjId);
      this.statusMessage.set(
        res.removedCount > 0 ? `Removed ${res.removedCount} duplicate question(s).` : 'No duplicate questions found.'
      );
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.bulkWorking.set(false);
    }
  }

  async openSourcePage(documentId: string, pageNumber: number): Promise<void> {
    this.errorMessage.set('');
    try {
      const detail = await firstValueFrom(this.http.get<DocumentDetailPreview>(`/api/documents/${documentId}`));
      this.sourcePreview.set(detail);
      this.previewPage.set(Math.min(Math.max(1, pageNumber || 1), Math.max(1, detail.pageCount)));
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    }
  }

  protected changePreviewPage(delta: number): void {
    const preview = this.sourcePreview();
    if (!preview) return;
    const next = this.previewPage() + delta;
    if (next >= 1 && next <= preview.pageCount) {
      this.previewPage.set(next);
    }
  }

  async generatePractice(): Promise<void> {
    const subjId = this.selectedSubjectId();
    if (!subjId || !this.practiceTopicId) return;
    this.generatingPractice.set(true);
    this.errorMessage.set('');
    try {
      await this.auth.ensureCsrfCookie();
      const marks = this.practiceFormat === 'LONG_ANSWER' ? 10 : (this.practiceFormat === 'MCQ' ? 2 : 5);
      const list = await firstValueFrom(
        this.http.post<PracticeQuestion[]>(`/api/pyq/subjects/${subjId}/practice`, {
          topicId: this.practiceTopicId,
          format: this.practiceFormat,
          marks,
          difficulty: 2,
        })
      );
      this.practiceQuestions.set(list);
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.generatingPractice.set(false);
    }
  }

  private renderChart(tr: PyqTrendsResponse): void {
    this.chart?.destroy();
    const canvas = this.freqCanvas?.nativeElement;
    if (!canvas || tr.topicFrequencies.length === 0) return;

    this.chart = new Chart(canvas, {
      type: 'bar',
      data: {
        labels: tr.topicFrequencies.map((t) => t.topicTitle),
        datasets: [
          {
            label: 'Question Appearances',
            data: tr.topicFrequencies.map((t) => t.questionCount),
            backgroundColor: '#8065B4',
            borderRadius: 8,
          },
        ],
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: { legend: { display: false } },
        scales: { y: { beginAtZero: true, ticks: { stepSize: 1 } } },
      },
    });
  }

  protected go(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
