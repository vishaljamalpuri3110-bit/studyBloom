import { HttpClient } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { LucideAngularModule, FileUp, Sparkles, CheckCircle2, Trash2, BookOpen } from 'lucide-angular';
import { firstValueFrom } from 'rxjs';
import { AuthStore } from '../../core/auth/auth.store';
import { FeatureFlagsService } from '../../core/features/feature-flags.service';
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
import { LearningApiService } from '../learning/learning-api.service';
import {
  CurriculumService,
  EditableUnitDraft,
  SubjectSummary,
  SyllabusDraftResponse,
  UploadedDocumentSummary,
} from './curriculum.service';

interface DocumentDetailPreview {
  id: string;
  filename: string;
  docType: string;
  pageCount: number;
  pages: Array<{ pageNumber: number; text: string }>;
}

type PipelineStage = 'IDLE' | 'UPLOADING' | 'EXTRACTING' | 'ANALYZING' | 'GENERATING' | 'READY' | 'FAILED';

@Component({
  selector: 'app-syllabus',
  standalone: true,
  imports: [
    FormsModule,
    LucideAngularModule,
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
      pageTitle="Syllabus & Notes"
      [displayName]="auth.user()?.displayName || 'Student'"
      [examGoal]="auth.user()?.examGoal || ''"
      [xp]="auth.user()?.xp ?? 0"
      [streak]="auth.user()?.currentStreak ?? 0"
      (logoutRequested)="auth.logout()"
    >
      <sb-page-header
        title="Syllabus & Notes"
        subtitle="Upload your syllabus or lecture notes, review extracted topics, and approve your curriculum."
      >
        <div actions>
          <sb-secondary-button size="sm" tone="neutral" (clicked)="go('/subjects')">
            Manage Subjects
          </sb-secondary-button>
        </div>
      </sb-page-header>

      @if (loading()) {
        <sb-loading-state label="Loading your subjects and documents..." />
      } @else if (subjects().length === 0) {
        <sb-empty-state
          title="Create a subject first"
          description="Every uploaded syllabus and study note belongs to one of your subjects."
          character="manii"
          pose="explaining"
          expression="warm"
          actionLabel="Create Subject"
          (action)="go('/subjects')"
        />
      } @else {
        <div class="space-y-6">
          <sb-mascot-message
            character="manii"
            pose="explaining"
            expression="warm"
            variant="avatar"
            size="md"
            message="Upload your syllabus PDF (max 15MB), decompose it into clean topics, approve your draft, and generate topic notes & flashcards."
          />

          @if (pipelineStage() !== 'IDLE') {
            <div
              class="rounded-2xl border p-4 space-y-2.5"
              [style.background-color]="pipelineStage() === 'FAILED' ? 'var(--sb-error-bg)' : 'var(--sb-surface)'"
              [style.border-color]="pipelineStage() === 'FAILED' ? 'var(--sb-error-border)' : 'var(--sb-border)'"
              role="status"
            >
              <div class="flex items-center justify-between text-xs font-semibold">
                <span>Processing status</span>
                <span style="color: var(--sb-primary);">{{ stageLabel() }}</span>
              </div>
              <div class="grid grid-cols-5 gap-2 text-[11px]">
                @for (step of stageSteps; track step.key) {
                  <div
                    class="rounded-lg px-2 py-1.5 text-center border font-medium"
                    [style.background-color]="isStepActiveOrDone(step.order) ? 'var(--sb-lavender)' : 'var(--sb-background)'"
                    [style.border-color]="isStepActiveOrDone(step.order) ? 'var(--sb-primary)' : 'var(--sb-border)'"
                    [style.color]="isStepActiveOrDone(step.order) ? 'var(--sb-primary-hover)' : 'var(--sb-muted)'"
                  >
                    {{ step.label }}
                  </div>
                }
              </div>
            </div>
          }

          @if (statusMessage()) {
            <div
              class="rounded-xl border px-4 py-3 text-sm flex flex-wrap items-center justify-between gap-3"
              style="background-color: var(--sb-success-bg); border-color: var(--sb-success-border); color: var(--sb-success-text);"
              role="status"
            >
              <span>{{ statusMessage() }}</span>
              @if (approvedJustNow()) {
                <div class="flex flex-wrap gap-2">
                  <sb-primary-button size="sm" [loading]="generatingMaterials()" (clicked)="generateMaterials()">
                    <lucide-icon [img]="SparklesIcon" class="w-3.5 h-3.5" aria-hidden="true" />
                    <span>Generate Learning Materials</span>
                  </sb-primary-button>
                  <sb-secondary-button size="sm" (clicked)="go('/subjects/' + selectedSubjectId())">
                    <lucide-icon [img]="BookIcon" class="w-3.5 h-3.5" aria-hidden="true" />
                    <span>Open Subject Topics</span>
                  </sb-secondary-button>
                </div>
              }
            </div>
          }
          @if (errorMessage()) {
            <div
              class="rounded-xl border px-4 py-3 text-sm"
              style="background-color: var(--sb-error-bg); border-color: var(--sb-error-border); color: var(--sb-error-text);"
              role="alert"
            >
              {{ errorMessage() }}
            </div>
          }

          <sb-study-card variant="soft" title="Upload Course Document" subtitle="Page-aware PDF extraction with Apache PDFBox">
            <div class="grid grid-cols-1 md:grid-cols-4 gap-4 items-end">
              <div>
                <label for="syl-subject" class="block text-sm font-medium mb-1.5">Subject</label>
                <select
                  id="syl-subject"
                  class="sb-input"
                  [ngModel]="selectedSubjectId()"
                  (ngModelChange)="onSubjectChange($event)"
                >
                  @for (s of subjects(); track s.id) {
                    <option [value]="s.id">{{ s.name }}</option>
                  }
                </select>
              </div>

              <div>
                <label for="syl-doctype" class="block text-sm font-medium mb-1.5">Document type</label>
                <select
                  id="syl-doctype"
                  class="sb-input"
                  [ngModel]="docType()"
                  (ngModelChange)="docType.set($event)"
                >
                  <option value="SYLLABUS">Syllabus PDF</option>
                  <option value="NOTES">Lecture Notes PDF</option>
                  <option value="PYQ">Previous-Year Paper PDF</option>
                </select>
              </div>

              <div>
                <label for="syl-file" class="block text-sm font-medium mb-1.5">PDF file (max 15MB)</label>
                <input
                  id="syl-file"
                  type="file"
                  accept="application/pdf,.pdf"
                  class="w-full text-xs"
                  (change)="onFileSelected($event)"
                />
              </div>

              <div>
                <sb-primary-button
                  [fullWidth]="true"
                  [disabled]="!selectedFile()"
                  [loading]="uploading()"
                  (clicked)="upload()"
                >
                  <lucide-icon [img]="UploadIcon" class="w-4 h-4" aria-hidden="true" />
                  <span>Upload PDF</span>
                </sb-primary-button>
              </div>
            </div>
          </sb-study-card>

          <sb-study-card variant="flat" title="Uploaded Documents" subtitle="Indexed per page for syllabus parsing, flashcards, and grounded AI Tutor">
            @if (documents().length === 0) {
              <p class="text-sm m-0" style="color: var(--sb-muted);">
                No documents uploaded for this subject yet.
              </p>
            } @else {
              <ul class="list-none m-0 p-0 divide-y" style="border-color: var(--sb-border);">
                @for (doc of documents(); track doc.id) {
                  <li class="py-3 flex flex-wrap items-center justify-between gap-3">
                    <div class="min-w-0">
                      <p class="m-0 text-sm font-semibold truncate">{{ doc.filename }}</p>
                      <p class="sb-label m-0">
                        {{ doc.docType }} · {{ doc.pageCount }} pages · Ready
                      </p>
                    </div>
                    <div class="flex flex-wrap items-center gap-2 shrink-0">
                      <sb-secondary-button
                        size="sm"
                        tone="neutral"
                        (clicked)="openDocumentPreview(doc.id)"
                      >
                        Preview Pages
                      </sb-secondary-button>
                      @if (doc.docType === 'SYLLABUS') {
                        <sb-secondary-button
                          size="sm"
                          tone="lavender"
                          [loading]="decomposing()"
                          (clicked)="decompose(doc.id)"
                        >
                          <lucide-icon [img]="SparklesIcon" class="w-3.5 h-3.5" aria-hidden="true" />
                          <span>Decompose Syllabus</span>
                        </sb-secondary-button>
                      }
                      <button
                        type="button"
                        class="p-2 rounded-lg border-0 bg-transparent cursor-pointer"
                        style="color: var(--sb-muted);"
                        aria-label="Delete document"
                        (click)="deleteDoc(doc.id)"
                      >
                        <lucide-icon [img]="TrashIcon" class="w-4 h-4" />
                      </button>
                    </div>
                  </li>
                }
              </ul>
            }
          </sb-study-card>

          @if (activeDraft(); as draft) {
            <sb-study-card
              variant="flat"
              title="Syllabus Draft Editor"
              [subtitle]="draft.status === 'APPROVED' ? 'Approved curriculum — you can still refine topics or generate materials below' : 'Review & edit units/topics, then click Approve Curriculum'"
            >
              @if (draft.aiSource === 'HEURISTIC_FALLBACK') {
                <div
                  class="mb-4 rounded-xl border px-3.5 py-2.5 text-xs"
                  style="background-color: var(--sb-warning-bg); border-color: var(--sb-warning-border); color: var(--sb-warning-text);"
                >
                  Extracted with local structural rules because Gemini API is not configured. Please review or edit unit and topic names before approving.
                </div>
              }

              @if (duplicateTopicTitles().size > 0) {
                <div
                  class="mb-4 rounded-xl border px-3.5 py-2.5 text-xs"
                  style="background-color: var(--sb-error-bg); border-color: var(--sb-error-border); color: var(--sb-error-text);"
                  role="alert"
                >
                  Duplicate topic title(s) detected ({{ duplicateTopicTitles().size }}). Rename or remove duplicates before approving to keep mastery and flashcards clean.
                </div>
              }

              <div class="space-y-5">
                <div class="flex flex-wrap items-center justify-between gap-2">
                  <div class="flex flex-wrap items-center gap-2">
                    <span
                      class="inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-xs font-semibold border"
                      [style.background-color]="draft.status === 'APPROVED' ? 'var(--sb-mint)' : 'var(--sb-warning-bg)'"
                      [style.border-color]="draft.status === 'APPROVED' ? 'var(--sb-success-border)' : 'var(--sb-warning-border)'"
                      [style.color]="draft.status === 'APPROVED' ? 'var(--sb-success-text)' : 'var(--sb-warning-text)'"
                    >
                      Status: {{ draft.status }}
                    </span>
                    <span
                      class="inline-flex items-center rounded-full px-3 py-1 text-xs font-medium border"
                      [style.background-color]="draft.aiSource === 'HEURISTIC_FALLBACK' ? 'var(--sb-warning-bg)' : 'var(--sb-lavender)'"
                      [style.border-color]="draft.aiSource === 'HEURISTIC_FALLBACK' ? 'var(--sb-warning-border)' : 'var(--sb-border)'"
                      [style.color]="draft.aiSource === 'HEURISTIC_FALLBACK' ? 'var(--sb-warning-text)' : 'var(--sb-primary-hover)'"
                    >
                      {{ draft.aiSource === 'HEURISTIC_FALLBACK' ? 'Confidence: Needs Review (Heuristic)' : 'Confidence: AI Extracted' }}
                    </span>
                  </div>
                  <sb-secondary-button size="sm" tone="neutral" (clicked)="addUnit()">
                    + Add Unit
                  </sb-secondary-button>
                </div>

                @for (unit of draftUnits(); track $index; let uIdx = $index) {
                  <div class="rounded-xl border p-4 space-y-3" style="border-color: var(--sb-border); background-color: var(--sb-background);">
                    <div class="flex flex-wrap items-center gap-2">
                      <input
                        type="text"
                        class="sb-input font-semibold flex-1 min-w-[200px]"
                        [(ngModel)]="unit.title"
                        [attr.aria-label]="'Unit ' + (uIdx + 1) + ' title'"
                        placeholder="Unit title"
                      />
                      <button
                        type="button"
                        class="px-2.5 py-2 rounded-lg border text-xs cursor-pointer disabled:opacity-40"
                        style="background-color: var(--sb-surface); border-color: var(--sb-border);"
                        [disabled]="uIdx === 0"
                        aria-label="Move unit up"
                        (click)="moveUnit(uIdx, -1)"
                      >↑</button>
                      <button
                        type="button"
                        class="px-2.5 py-2 rounded-lg border text-xs cursor-pointer disabled:opacity-40"
                        style="background-color: var(--sb-surface); border-color: var(--sb-border);"
                        [disabled]="uIdx === draftUnits().length - 1"
                        aria-label="Move unit down"
                        (click)="moveUnit(uIdx, 1)"
                      >↓</button>
                      <button
                        type="button"
                        class="px-2.5 py-2 rounded-lg border text-xs font-medium cursor-pointer disabled:opacity-40"
                        style="border-color: var(--sb-border); background-color: var(--sb-surface); color: var(--sb-error-text);"
                        [disabled]="draftUnits().length <= 1"
                        (click)="removeUnit(uIdx)"
                      >Remove Unit</button>
                    </div>

                    <div class="space-y-2.5">
                      @for (topic of unit.topics; track $index; let tIdx = $index) {
                        <div class="grid grid-cols-1 sm:grid-cols-12 gap-2 items-center p-2.5 rounded-lg border" style="background-color: var(--sb-surface); border-color: var(--sb-border);">
                          <input
                            type="text"
                            class="sm:col-span-5 px-2.5 py-1.5 rounded-lg border text-sm"
                            style="border-color: var(--sb-border);"
                            [(ngModel)]="topic.title"
                            [attr.aria-label]="'Topic title ' + (tIdx + 1)"
                            placeholder="Topic title"
                          />
                          <select
                            class="sm:col-span-2 px-2 py-1.5 rounded-lg border text-xs"
                            style="border-color: var(--sb-border); background-color: var(--sb-surface);"
                            [(ngModel)]="topic.difficultyLevel"
                            aria-label="Topic difficulty"
                          >
                            <option [ngValue]="1">Easy</option>
                            <option [ngValue]="2">Medium</option>
                            <option [ngValue]="3">Hard</option>
                          </select>
                          <input
                            type="number"
                            min="15"
                            max="240"
                            class="sm:col-span-2 px-2.5 py-1.5 rounded-lg border text-sm"
                            style="border-color: var(--sb-border);"
                            [(ngModel)]="topic.estimatedMinutes"
                            aria-label="Estimated minutes"
                            title="Estimated minutes"
                          />
                          <div class="sm:col-span-3 flex items-center justify-end gap-1">
                            <button
                              type="button"
                              class="px-2 py-1.5 rounded-lg border text-xs cursor-pointer disabled:opacity-40"
                              style="border-color: var(--sb-border); background-color: var(--sb-surface);"
                              [disabled]="tIdx === 0"
                              aria-label="Move topic up"
                              (click)="moveTopic(uIdx, tIdx, -1)"
                            >↑</button>
                            <button
                              type="button"
                              class="px-2 py-1.5 rounded-lg border text-xs cursor-pointer disabled:opacity-40"
                              style="border-color: var(--sb-border); background-color: var(--sb-surface);"
                              [disabled]="tIdx === unit.topics.length - 1"
                              aria-label="Move topic down"
                              (click)="moveTopic(uIdx, tIdx, 1)"
                            >↓</button>
                            <button
                              type="button"
                              class="text-xs font-medium px-2 py-1.5 rounded-lg border cursor-pointer disabled:opacity-40"
                              style="border-color: var(--sb-border); background-color: var(--sb-surface); color: var(--sb-error-text);"
                              [disabled]="unit.topics.length <= 1"
                              (click)="removeTopic(uIdx, tIdx)"
                            >Remove</button>
                          </div>
                        </div>
                      }
                    </div>

                    <div class="pt-1">
                      <button
                        type="button"
                        class="text-xs font-semibold px-3 py-1.5 rounded-lg border cursor-pointer hover:bg-[var(--sb-lavender)]/40 transition-colors"
                        style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-primary);"
                        (click)="addTopic(uIdx)"
                      >
                        + Add Topic to {{ unit.title || ('Unit ' + (uIdx + 1)) }}
                      </button>
                    </div>
                  </div>
                }

                <div class="flex flex-wrap justify-end gap-3 pt-2">
                  @if (draft.status === 'APPROVED') {
                    <sb-secondary-button size="sm" tone="lavender" [loading]="generatingMaterials()" (clicked)="generateMaterials()">
                      <lucide-icon [img]="SparklesIcon" class="w-3.5 h-3.5" aria-hidden="true" />
                      <span>Generate Topic Materials &amp; Flashcards</span>
                    </sb-secondary-button>
                  }
                  <sb-secondary-button size="sm" tone="neutral" [loading]="savingDraft()" (clicked)="saveDraft()">
                    Save Draft Changes
                  </sb-secondary-button>
                  <sb-primary-button size="sm" [loading]="approving()" (clicked)="approveDraft()">
                    <lucide-icon [img]="CheckIcon" class="w-4 h-4" aria-hidden="true" />
                    <span>{{ draft.status === 'APPROVED' ? 'Re-Approve Curriculum' : 'Approve & Save Curriculum' }}</span>
                  </sb-primary-button>
                </div>
              </div>
            </sb-study-card>
          }

          @if (flags.experimentalEnabled()) {
            <div class="grid grid-cols-1 lg:grid-cols-2 gap-6">
              <sb-study-card title="Handwritten Notes OCR (Optional)" subtitle="Convert note photos via PaddleOCR service">
                <div class="space-y-3">
                  <input
                    type="file"
                    accept="image/png,image/jpeg,.png,.jpg,.jpeg"
                    class="w-full text-xs"
                    (change)="onImageSelected($event)"
                  />
                  <sb-secondary-button size="sm" tone="lavender" [disabled]="!selectedImage()" [loading]="processingOcr()" (clicked)="uploadHandwrittenNote()">
                    Extract Notes &amp; Flashcards
                  </sb-secondary-button>
                </div>
              </sb-study-card>

              <sb-study-card title="YouTube-to-Notes (Optional)" subtitle="Generate structured notes from permitted public captions">
                <div class="space-y-3">
                  <input
                    type="url"
                    [(ngModel)]="youtubeUrl"
                    placeholder="https://www.youtube.com/watch?v=..."
                    class="sb-input"
                  />
                  <sb-secondary-button size="sm" tone="lavender" [disabled]="!youtubeUrl.trim()" [loading]="processingYoutube()" (clicked)="convertYoutube()">
                    Generate Lecture Notes
                  </sb-secondary-button>
                </div>
              </sb-study-card>
            </div>
          }
        </div>
      }
      @if (documentPreview(); as preview) {
        <div
          class="fixed inset-0 z-50 flex items-center justify-center p-4"
          style="background-color: rgba(57, 51, 68, 0.45);"
          role="dialog"
          aria-modal="true"
          aria-label="Document page preview"
          (click)="documentPreview.set(null)"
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
                <sb-secondary-button size="sm" tone="neutral" (clicked)="documentPreview.set(null)">Close</sb-secondary-button>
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
export class SyllabusComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly http = inject(HttpClient);
  private readonly curriculum = inject(CurriculumService);
  private readonly learningApi = inject(LearningApiService);
  protected readonly flags = inject(FeatureFlagsService);
  protected readonly auth = inject(AuthStore);

  protected readonly UploadIcon = FileUp;
  protected readonly SparklesIcon = Sparkles;
  protected readonly CheckIcon = CheckCircle2;
  protected readonly TrashIcon = Trash2;
  protected readonly BookIcon = BookOpen;

  protected readonly loading = signal(true);
  protected readonly uploading = signal(false);
  protected readonly decomposing = signal(false);
  protected readonly savingDraft = signal(false);
  protected readonly approving = signal(false);
  protected readonly generatingMaterials = signal(false);
  protected readonly approvedJustNow = signal(false);
  protected readonly processingOcr = signal(false);
  protected readonly processingYoutube = signal(false);
  protected readonly pipelineStage = signal<PipelineStage>('IDLE');

  protected readonly stageSteps = [
    { key: 'UPLOADING', label: 'Uploading', order: 1 },
    { key: 'EXTRACTING', label: 'Extracting', order: 2 },
    { key: 'ANALYZING', label: 'Analyzing', order: 3 },
    { key: 'GENERATING', label: 'Generating content', order: 4 },
    { key: 'READY', label: 'Ready', order: 5 },
  ];

  protected readonly subjects = signal<SubjectSummary[]>([]);
  protected readonly selectedSubjectId = signal('');
  protected readonly docType = signal<'SYLLABUS' | 'NOTES' | 'PYQ'>('SYLLABUS');
  protected readonly selectedFile = signal<File | null>(null);
  protected readonly selectedImage = signal<File | null>(null);
  protected youtubeUrl = '';
  protected readonly documents = signal<UploadedDocumentSummary[]>([]);
  protected readonly activeDraft = signal<SyllabusDraftResponse | null>(null);
  protected readonly draftUnits = signal<EditableUnitDraft[]>([]);
  protected readonly statusMessage = signal('');
  protected readonly errorMessage = signal('');
  protected readonly documentPreview = signal<DocumentDetailPreview | null>(null);
  protected readonly previewPage = signal(1);

  protected readonly activePreviewText = computed(() => {
    const preview = this.documentPreview();
    if (!preview) return '';
    const page = preview.pages.find((p) => p.pageNumber === this.previewPage());
    return page?.text || 'No extracted text available for this page.';
  });

  protected duplicateTopicTitles(): Set<string> {
    const counts = new Map<string, number>();
    for (const u of this.draftUnits()) {
      for (const t of u.topics) {
        const norm = (t.title ?? '').trim().toLowerCase().replace(/\s+/g, ' ');
        if (!norm) continue;
        counts.set(norm, (counts.get(norm) ?? 0) + 1);
      }
    }
    const dups = new Set<string>();
    for (const [k, v] of counts.entries()) {
      if (v > 1) dups.add(k);
    }
    return dups;
  }

  async openDocumentPreview(documentId: string): Promise<void> {
    this.errorMessage.set('');
    try {
      const detail = await firstValueFrom(this.http.get<DocumentDetailPreview>(`/api/documents/${documentId}`));
      this.documentPreview.set(detail);
      this.previewPage.set(1);
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    }
  }

  protected changePreviewPage(delta: number): void {
    const preview = this.documentPreview();
    if (!preview) return;
    const next = this.previewPage() + delta;
    if (next >= 1 && next <= preview.pageCount) {
      this.previewPage.set(next);
    }
  }

  async ngOnInit(): Promise<void> {
    try {
      const list = await this.curriculum.listSubjects();
      this.subjects.set(list);
      const paramId = this.route.snapshot.queryParamMap.get('subjectId');
      const initial = list.find((s) => s.id === paramId)?.id ?? list[0]?.id ?? '';
      if (initial) {
        this.selectedSubjectId.set(initial);
        await this.loadSubjectWorkspace(initial);
      }
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.loading.set(false);
    }
  }

  protected stageLabel(): string {
    switch (this.pipelineStage()) {
      case 'UPLOADING': return 'Uploading PDF...';
      case 'EXTRACTING': return 'Extracting text & pages...';
      case 'ANALYZING': return 'Analyzing syllabus structure...';
      case 'GENERATING': return 'Generating learning content...';
      case 'READY': return 'Ready';
      case 'FAILED': return 'Failed';
      default: return '';
    }
  }

  protected isStepActiveOrDone(order: number): boolean {
    const orderMap: Record<PipelineStage, number> = {
      IDLE: 0,
      UPLOADING: 1,
      EXTRACTING: 2,
      ANALYZING: 3,
      GENERATING: 4,
      READY: 5,
      FAILED: 0,
    };
    return orderMap[this.pipelineStage()] >= order;
  }

  async onSubjectChange(subjectId: string): Promise<void> {
    this.selectedSubjectId.set(subjectId);
    this.approvedJustNow.set(false);
    await this.loadSubjectWorkspace(subjectId);
  }

  private async loadSubjectWorkspace(subjectId: string): Promise<void> {
    this.documents.set(await this.curriculum.listDocuments(subjectId));
    const syllabi = await this.curriculum.listSyllabi(subjectId);
    const latest = syllabi[0] ?? null;
    this.activeDraft.set(latest);
    this.draftUnits.set(latest ? structuredClone(latest.units) : []);
  }

  protected onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0] ?? null;
    this.errorMessage.set('');
    if (file && file.size > 15 * 1024 * 1024) {
      this.errorMessage.set('File exceeds the maximum allowed size of 15MB.');
      this.selectedFile.set(null);
      return;
    }
    this.selectedFile.set(file);
  }

  async upload(): Promise<void> {
    const file = this.selectedFile();
    const subjectId = this.selectedSubjectId();
    if (!file || !subjectId) return;

    this.uploading.set(true);
    this.errorMessage.set('');
    this.statusMessage.set('');
    this.pipelineStage.set('UPLOADING');
    try {
      const stageTimer = setTimeout(() => {
        if (this.uploading()) this.pipelineStage.set('EXTRACTING');
      }, 350);
      const uploaded = await this.curriculum.uploadPdf(subjectId, this.docType(), file);
      clearTimeout(stageTimer);
      this.selectedFile.set(null);
      this.pipelineStage.set('READY');
      this.statusMessage.set(`Extracted ${uploaded.pageCount} page(s) from ${uploaded.filename}.`);
      await this.loadSubjectWorkspace(subjectId);
    } catch (err) {
      this.pipelineStage.set('FAILED');
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.uploading.set(false);
    }
  }

  async decompose(documentId: string): Promise<void> {
    const subjectId = this.selectedSubjectId();
    if (!subjectId) return;

    this.decomposing.set(true);
    this.errorMessage.set('');
    this.statusMessage.set('');
    this.pipelineStage.set('ANALYZING');
    try {
      const draft = await this.curriculum.decomposeSyllabus(subjectId, documentId);
      this.activeDraft.set(draft);
      this.draftUnits.set(structuredClone(draft.units));
      this.pipelineStage.set('READY');
      this.statusMessage.set('Syllabus draft ready. Review and edit units below, then approve your curriculum.');
    } catch (err) {
      this.pipelineStage.set('FAILED');
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.decomposing.set(false);
    }
  }

  protected addUnit(): void {
    const units = structuredClone(this.draftUnits());
    const idx = units.length + 1;
    units.push({
      title: `Unit ${idx}: New Unit`,
      description: '',
      topics: [
        {
          title: 'New Topic',
          moduleName: `Unit ${idx}`,
          description: '',
          learningObjectives: [],
          prerequisiteTitles: [],
          estimatedMinutes: 35,
          difficultyLevel: 2,
        },
      ],
    });
    this.draftUnits.set(units);
  }

  protected removeUnit(unitIndex: number): void {
    const units = structuredClone(this.draftUnits());
    if (units.length > 1) {
      units.splice(unitIndex, 1);
      this.draftUnits.set(units);
    }
  }

  protected moveUnit(unitIndex: number, delta: number): void {
    const units = structuredClone(this.draftUnits());
    const target = unitIndex + delta;
    if (target < 0 || target >= units.length) return;
    [units[unitIndex], units[target]] = [units[target], units[unitIndex]];
    this.draftUnits.set(units);
  }

  protected addTopic(unitIndex: number): void {
    const units = structuredClone(this.draftUnits());
    const unit = units[unitIndex];
    if (!unit) return;
    unit.topics.push({
      title: 'New Topic',
      moduleName: unit.title,
      description: '',
      learningObjectives: [],
      prerequisiteTitles: [],
      estimatedMinutes: 35,
      difficultyLevel: 2,
    });
    this.draftUnits.set(units);
  }

  protected moveTopic(unitIndex: number, topicIndex: number, delta: number): void {
    const units = structuredClone(this.draftUnits());
    const topics = units[unitIndex]?.topics;
    if (!topics) return;
    const target = topicIndex + delta;
    if (target < 0 || target >= topics.length) return;
    [topics[topicIndex], topics[target]] = [topics[target], topics[topicIndex]];
    this.draftUnits.set(units);
  }

  protected removeTopic(unitIndex: number, topicIndex: number): void {
    const units = structuredClone(this.draftUnits());
    if (units[unitIndex] && units[unitIndex].topics.length > 1) {
      units[unitIndex].topics.splice(topicIndex, 1);
      this.draftUnits.set(units);
    }
  }

  async saveDraft(): Promise<void> {
    const draft = this.activeDraft();
    if (!draft) return;

    this.savingDraft.set(true);
    this.errorMessage.set('');
    try {
      const updated = await this.curriculum.updateDraft(draft.id, this.draftUnits());
      this.activeDraft.set(updated);
      this.draftUnits.set(structuredClone(updated.units));
      this.statusMessage.set('Draft changes saved.');
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.savingDraft.set(false);
    }
  }

  async approveDraft(): Promise<void> {
    const draft = this.activeDraft();
    if (!draft) return;

    this.approving.set(true);
    this.errorMessage.set('');
    this.pipelineStage.set('ANALYZING');
    try {
      await this.curriculum.updateDraft(draft.id, this.draftUnits());
      await this.curriculum.approveSyllabus(draft.id);
      await this.loadSubjectWorkspace(this.selectedSubjectId());
      this.pipelineStage.set('READY');
      this.approvedJustNow.set(true);
      this.statusMessage.set('Curriculum approved! Generate starter lessons & flashcards for your topics now, or open your subject.');
    } catch (err) {
      this.pipelineStage.set('FAILED');
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.approving.set(false);
    }
  }

  async generateMaterials(): Promise<void> {
    const subjectId = this.selectedSubjectId();
    if (!subjectId) return;
    this.generatingMaterials.set(true);
    this.errorMessage.set('');
    this.pipelineStage.set('GENERATING');
    try {
      const res = await this.learningApi.generateSubjectMaterials(subjectId);
      this.pipelineStage.set('READY');
      this.statusMessage.set(
        `Generated ${res.lessonsGenerated} topic lesson(s) and ${res.flashcardsCreated} new flashcard(s) across ${res.topicsProcessed} topic(s).`
      );
    } catch (err) {
      this.pipelineStage.set('FAILED');
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.generatingMaterials.set(false);
    }
  }

  async deleteDoc(documentId: string): Promise<void> {
    try {
      await this.curriculum.deleteDocument(documentId);
      await this.loadSubjectWorkspace(this.selectedSubjectId());
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    }
  }

  protected onImageSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.selectedImage.set(input.files?.[0] ?? null);
  }

  async uploadHandwrittenNote(): Promise<void> {
    const img = this.selectedImage();
    const subjectId = this.selectedSubjectId();
    if (!img || !subjectId) return;
    this.processingOcr.set(true);
    this.errorMessage.set('');
    this.statusMessage.set('');
    try {
      await this.auth.ensureCsrfCookie();
      const form = new FormData();
      form.append('subjectId', subjectId);
      form.append('file', img);
      const res = await firstValueFrom(
        this.http.post<{ note: { title: string }; flashcardsCreated: number }>('/api/notes/handwritten-ocr', form)
      );
      this.statusMessage.set(`OCR extracted "${res.note.title}" and created ${res.flashcardsCreated} flashcards.`);
      this.selectedImage.set(null);
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.processingOcr.set(false);
    }
  }

  async convertYoutube(): Promise<void> {
    const subjectId = this.selectedSubjectId();
    if (!this.youtubeUrl.trim() || !subjectId) return;
    this.processingYoutube.set(true);
    this.errorMessage.set('');
    this.statusMessage.set('');
    try {
      await this.auth.ensureCsrfCookie();
      const res = await firstValueFrom(
        this.http.post<{ note: { title: string }; flashcardsCreated: number }>('/api/notes/youtube', {
          subjectId,
          videoUrl: this.youtubeUrl.trim(),
        })
      );
      this.statusMessage.set(`Generated "${res.note.title}" and ${res.flashcardsCreated} flashcards from transcript.`);
      this.youtubeUrl = '';
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.processingYoutube.set(false);
    }
  }

  protected go(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
