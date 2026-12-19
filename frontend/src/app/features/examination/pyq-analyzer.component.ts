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
Chart.defaults.color = '#393344';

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

          <sb-study-card title="Upload or Select Past Paper" subtitle="Extracts complete numbered questions, marks, and syllabus topic links">
            <div class="grid grid-cols-1 md:grid-cols-12 gap-4 items-end">
              <div class="md:col-span-3">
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

              <div class="md:col-span-4">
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
                <label for="pyq-upload" class="block text-xs font-medium mb-1">Or upload new PYQ PDF</label>
                <input
                  id="pyq-upload"
                  type="file"
                  accept="application/pdf,.pdf"
                  class="w-full text-xs"
                  (change)="onFileSelected($event)"
                />
              </div>

              <div class="md:col-span-2">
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
                <sb-study-card title="Historical Topic Frequency" [subtitle]="tr.totalPapers + ' paper(s) · ' + tr.totalQuestions + ' questions'">
                  <div class="h-64">
                    <canvas #freqCanvas></canvas>
                  </div>
                </sb-study-card>

                <sb-study-card title="Recurring Topic Summary" subtitle="Historical frequency across uploaded papers">
                  @if (tr.topicFrequencies.length === 0) {
                    <p class="text-sm m-0" style="color: var(--sb-muted);">
                      Approve your syllabus topics and assign low-confidence questions below to see topic trends.
                    </p>
                  } @else {
                    <ul class="list-none m-0 p-0 divide-y text-sm" style="border-color: var(--sb-border);">
                      @for (tf of tr.topicFrequencies.slice(0, 6); track tf.topicId) {
                        <li class="py-2.5 flex items-center justify-between gap-3">
                          <div class="min-w-0">
                            <p class="m-0 font-medium truncate">{{ tf.topicTitle }}</p>
                            <p class="sb-label m-0 text-xs">{{ tf.sourceDocuments.join(', ') }}</p>
                          </div>
                          <span class="text-xs font-semibold shrink-0" style="color: var(--sb-primary);">
                            {{ tf.questionCount }} Qs · {{ tf.totalMarks }}m
                          </span>
                        </li>
                      }
                    </ul>
                  }
                </sb-study-card>
              </div>

              <sb-study-card title="Extracted Questions" subtitle="Filter by topic or marks, edit fragments, and approve uncertain mappings">
                <div class="grid grid-cols-1 sm:grid-cols-3 gap-3 mb-5 pb-4 border-b" style="border-color: var(--sb-border);">
                  <div>
                    <label for="f-topic" class="block text-xs font-medium mb-1">Filter by Topic</label>
                    <select id="f-topic" class="sb-input" [ngModel]="filterTopic()" (ngModelChange)="filterTopic.set($event)">
                      <option value="">All Topics</option>
                      @for (t of subjectTopics(); track t.id) {
                        <option [value]="t.id">{{ t.title }}</option>
                      }
                    </select>
                  </div>
                  <div>
                    <label for="f-marks" class="block text-xs font-medium mb-1">Minimum Marks</label>
                    <select id="f-marks" class="sb-input" [ngModel]="filterMinMarks()" (ngModelChange)="filterMinMarks.set(+$event)">
                      <option [value]="0">Any marks</option>
                      <option [value]="5">5+ marks</option>
                      <option [value]="8">8+ marks</option>
                      <option [value]="10">10+ marks</option>
                    </select>
                  </div>
                  <div class="flex items-end">
                    <label class="inline-flex items-center gap-2 text-xs font-medium cursor-pointer pb-2">
                      <input type="checkbox" [ngModel]="onlyNeedsReview()" (ngModelChange)="onlyNeedsReview.set($event)" />
                      <span>Show low-confidence / unapproved only</span>
                    </label>
                  </div>
                </div>

                @if (filteredQuestions().length === 0) {
                  <p class="text-sm m-0" style="color: var(--sb-muted);">No questions match the current filter.</p>
                } @else {
                  <ul class="list-none m-0 p-0 divide-y" style="border-color: var(--sb-border);">
                    @for (q of filteredQuestions(); track q.id) {
                      <li class="py-4 space-y-2.5">
                        @if (editingId() === q.id) {
                          <div class="p-3.5 rounded-xl border space-y-3" style="background-color: var(--sb-background); border-color: var(--sb-border);">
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
                        } @else {
                          <div class="flex flex-wrap items-start justify-between gap-3">
                            <div class="flex-1 min-w-0 space-y-1.5">
                              <div class="flex flex-wrap items-center gap-2 text-xs">
                                @if (q.questionNumber) {
                                  <span class="rounded-md px-2 py-0.5 font-semibold" style="background-color: var(--sb-lavender); color: var(--sb-primary-hover);">
                                    {{ q.questionNumber }}
                                  </span>
                                }
                                @if (q.sectionLabel) {
                                  <span class="text-xs font-medium" style="color: var(--sb-muted);">{{ q.sectionLabel }}</span>
                                }
                                <span class="rounded-full px-2 py-0.5 font-medium border" style="background-color: var(--sb-background); border-color: var(--sb-border);">
                                  {{ q.marks }} marks
                                </span>
                                @if (q.confidence === 'LOW' || !q.topicId) {
                                  <span class="rounded-full px-2 py-0.5 font-medium" style="background-color: var(--sb-warning-bg); color: var(--sb-warning-text);">
                                    Needs Review
                                  </span>
                                } @else if (q.approved) {
                                  <span class="rounded-full px-2 py-0.5 font-medium" style="background-color: var(--sb-mint); color: var(--sb-success-text);">
                                    Approved
                                  </span>
                                }
                                @if (q.repeatedAcrossPapers) {
                                  <span class="rounded-full px-2 py-0.5 font-medium" style="background-color: var(--sb-lavender); color: var(--sb-primary);">
                                    Repeated
                                  </span>
                                }
                              </div>
                              <p class="m-0 text-sm font-medium leading-relaxed">{{ q.questionText }}</p>
                              <p class="sb-label m-0 text-xs">
                                Topic: {{ q.topicTitle }} · {{ q.sourcePaperTitle }} (p. {{ q.pageNumber }})
                              </p>
                            </div>

                            <div class="flex items-center gap-1.5 shrink-0">
                              @if (!q.approved) {
                                <sb-secondary-button size="sm" tone="lavender" (clicked)="approveQuestion(q.id)">
                                  Approve
                                </sb-secondary-button>
                              }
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

  protected readonly filterTopic = signal('');
  protected readonly filterMinMarks = signal(0);
  protected readonly onlyNeedsReview = signal(false);

  protected readonly editingId = signal<string | null>(null);
  protected editNum = '';
  protected editSection = '';
  protected editMarks = 5;
  protected editText = '';
  protected editTopicId = '';

  protected selectedDocumentId = '';

  protected readonly filteredQuestions = computed(() => {
    const tr = this.trends();
    if (!tr) return [];
    const tId = this.filterTopic();
    const minM = this.filterMinMarks();
    const reviewOnly = this.onlyNeedsReview();

    return tr.questions.filter((q) => {
      if (tId && q.topicId !== tId) return false;
      if (minM > 0 && q.marks < minM) return false;
      if (reviewOnly && q.approved && q.confidence !== 'LOW' && q.topicId) return false;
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
    this.subjectTopics.set(detail.units.flatMap((u) => u.topics));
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
      await this.onSubjectChange(this.selectedSubjectId());
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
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
