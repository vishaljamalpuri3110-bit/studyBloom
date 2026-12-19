import { HttpClient } from '@angular/common/http';
import {
  AfterViewInit,
  Component,
  ElementRef,
  OnDestroy,
  OnInit,
  ViewChild,
  inject,
  signal,
} from '@angular/core';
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

interface RuntimeLanguage {
  key: string;
  label: string;
  monacoLanguage: string;
}

interface ChallengePublic {
  id: string;
  subjectId: string;
  topicId: string | null;
  title: string;
  prompt: string;
  languageDefault: string;
  starterCode: Record<string, string>;
  sampleTestCases: Array<{ stdin: string; expectedOutput: string; hidden: boolean }>;
  hiddenTestCount: number;
  difficulty: number;
}

interface SubmissionResult {
  submissionId: string;
  challengeId: string;
  language: string;
  status: string;
  passedCount: number;
  totalCount: number;
  stdout: string;
  stderr: string;
  cpuTimeSec: string | null;
  memoryKb: string | null;
  remainingDailyQuota: number;
  testOutcomes: Array<{
    caseIndex: number;
    hidden: boolean;
    passed: boolean;
    expectedOutput: string;
    actualOutput: string;
  }>;
  createdAt: string;
}

@Component({
  selector: 'app-coder-arena',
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
      pageTitle="Coder Arena"
      [displayName]="auth.user()?.displayName || 'Student'"
      [examGoal]="auth.user()?.examGoal || ''"
      [xp]="auth.user()?.xp ?? 0"
      [streak]="auth.user()?.currentStreak ?? 0"
      (logoutRequested)="auth.logout()"
    >
      <sb-page-header
        eyebrow="Sandboxed Remote Execution (JDoodle)"
        title="Coder Arena"
        subtitle="Write code in Monaco Editor and evaluate against backend-managed test cases."
      >
        <div actions class="flex items-center gap-2">
          <span
            class="px-3 py-1 rounded-full text-xs font-semibold border"
            style="background-color: var(--sb-surface); border-color: var(--sb-border);"
          >
            Daily quota left: {{ remainingQuota() }}
          </span>
        </div>
      </sb-page-header>

      @if (loading()) {
        <sb-loading-state label="Loading Coder Arena..." />
      } @else if (subjects().length === 0) {
        <sb-empty-state
          title="Create a subject first"
          description="Add a subject to unlock syllabus-linked coding challenges and remote JDoodle execution."
          character="sora"
          pose="studying"
          expression="happy"
          actionLabel="Create Subject"
          (action)="go('/subjects')"
        />
      } @else {
        <div class="space-y-6">
          <sb-mascot-message
            character="sora"
            pose="studying"
            expression="happy"
            size="sm"
            message="All code runs remotely via the backend JDoodle execution service—never inside your browser or server JVM."
          />

          @if (!jdoodleConfigured()) {
            <div
              class="rounded-xl border px-4 py-3 text-sm"
              style="background-color: var(--sb-warning-bg); border-color: var(--sb-warning-border); color: var(--sb-warning-text);"
              role="status"
            >
              <strong>Remote execution setup needed:</strong> Backend JDoodle credentials (<code>JDOODLE_CLIENT_ID</code> and <code>JDOODLE_CLIENT_SECRET</code>) are not configured. You can write code in Monaco Editor and inspect test cases now, and run submissions once credentials are set in the backend environment.
            </div>
          }

          @if (errorMessage()) {
            <div
              class="rounded-xl border px-4 py-2.5 text-sm"
              style="background-color: var(--sb-error-bg); border-color: var(--sb-error-border); color: var(--sb-error-text);"
            >
              {{ errorMessage() }}
            </div>
          }

          <div class="grid grid-cols-1 lg:grid-cols-3 gap-6">
            <div class="space-y-5">
              <sb-study-card title="Challenge" subtitle="Subject & problem">
                <div class="space-y-3">
                  <div>
                    <label for="ca-subj" class="block text-xs font-medium mb-1">Subject</label>
                    <select
                      id="ca-subj"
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

                  @if (activeChallenge(); as ch) {
                    <div class="pt-2 border-t space-y-2" style="border-color: var(--sb-border);">
                      <h4 class="m-0 text-sm font-semibold">{{ ch.title }}</h4>
                      <p class="text-sm m-0 leading-relaxed" style="color: var(--sb-muted);">{{ ch.prompt }}</p>
                      <p class="sb-label m-0 text-xs">
                        Sample tests: {{ ch.sampleTestCases.length }} · Hidden backend tests: {{ ch.hiddenTestCount }}
                      </p>
                      @for (tc of ch.sampleTestCases; track $index) {
                        <div class="p-2.5 rounded-lg border text-xs" style="background-color: var(--sb-background); border-color: var(--sb-border);">
                          <div><strong>Input:</strong> <code>{{ tc.stdin }}</code></div>
                          <div><strong>Expected:</strong> <code>{{ tc.expectedOutput }}</code></div>
                        </div>
                      }
                    </div>
                  }
                </div>
              </sb-study-card>

              @if (submissions().length > 0) {
                <sb-study-card title="Recent Submissions" subtitle="Your execution history">
                  <ul class="list-none m-0 p-0 divide-y text-xs" style="border-color: var(--sb-border);">
                    @for (sub of submissions().slice(0, 6); track sub.submissionId) {
                      <li class="py-2 flex items-center justify-between gap-2">
                        <span>{{ sub.language }} · {{ sub.passedCount }}/{{ sub.totalCount }}</span>
                        <span class="font-semibold">{{ sub.status }}</span>
                      </li>
                    }
                  </ul>
                </sb-study-card>
              }
            </div>

            <div class="lg:col-span-2 space-y-5">
              <sb-study-card title="Code Editor" subtitle="Select language, test with custom input, or submit">
                <div class="space-y-3">
                  <div class="flex flex-wrap items-center justify-between gap-3">
                    <select
                      aria-label="Programming language"
                      class="px-3 py-2 rounded-xl border text-sm"
                      style="background-color: var(--sb-surface); border-color: var(--sb-border);"
                      [ngModel]="selectedLang()"
                      (ngModelChange)="onLanguageChange($event)"
                    >
                      @for (lang of languages(); track lang.key) {
                        <option [value]="lang.key">{{ lang.label }}</option>
                      }
                    </select>

                    <div class="flex flex-wrap gap-2">
                      <sb-secondary-button size="sm" tone="neutral" [disabled]="!jdoodleConfigured()" [loading]="running()" (clicked)="execute(true)">
                        Run Custom Input
                      </sb-secondary-button>
                      <sb-primary-button size="sm" [disabled]="!jdoodleConfigured()" [loading]="running()" (clicked)="execute(false)">
                        Submit &amp; Grade
                      </sb-primary-button>
                    </div>
                  </div>

                  <div
                    #monacoHost
                    class="w-full h-72 rounded-xl border overflow-hidden"
                    style="border-color: var(--sb-border);"
                    [class.hidden]="!monacoReady()"
                  ></div>

                  @if (!monacoReady()) {
                    <textarea
                      rows="12"
                      [(ngModel)]="sourceCode"
                      aria-label="Source code editor"
                      class="w-full p-3 rounded-xl border font-mono text-xs outline-none"
                      style="background-color: var(--sb-surface); border-color: var(--sb-border);"
                    ></textarea>
                  }

                  <div>
                    <label for="ca-stdin" class="block text-xs font-medium mb-1">Custom Standard Input (for Run)</label>
                    <textarea
                      id="ca-stdin"
                      rows="2"
                      [(ngModel)]="customStdin"
                      placeholder="Optional stdin for custom run..."
                      class="w-full p-2.5 rounded-xl border font-mono text-xs"
                      style="border-color: var(--sb-border);"
                    ></textarea>
                  </div>
                </div>
              </sb-study-card>

              @if (latestResult(); as res) {
                <sb-study-card [title]="'Result: ' + res.status" [subtitle]="'Passed ' + res.passedCount + ' / ' + res.totalCount + ' test cases'">
                  <div class="space-y-3 text-xs">
                    @if (res.cpuTimeSec || res.memoryKb) {
                      <p class="sb-label m-0">
                        CPU Time: {{ res.cpuTimeSec || '-' }}s · Memory: {{ res.memoryKb || '-' }} KB
                      </p>
                    }
                    @if (res.stdout) {
                      <div>
                        <strong>Stdout:</strong>
                        <pre class="m-0 mt-1 p-2.5 rounded-lg border overflow-x-auto" style="background-color: var(--sb-background); border-color: var(--sb-border);">{{ res.stdout }}</pre>
                      </div>
                    }
                    @if (res.stderr) {
                      <div>
                        <strong style="color: var(--sb-error-text);">Stderr / Notice:</strong>
                        <pre class="m-0 mt-1 p-2.5 rounded-lg border overflow-x-auto" style="background-color: var(--sb-error-bg); border-color: var(--sb-error-border); color: var(--sb-error-text);">{{ res.stderr }}</pre>
                      </div>
                    }
                    @if (res.testOutcomes.length > 0) {
                      <div class="space-y-1.5">
                        @for (tc of res.testOutcomes; track tc.caseIndex) {
                          <div class="flex items-center justify-between p-2 rounded-lg border" style="border-color: var(--sb-border);">
                            <span>Test #{{ tc.caseIndex }} {{ tc.hidden ? '(Hidden)' : '' }}</span>
                            <strong [style.color]="tc.passed ? 'var(--sb-success-text)' : 'var(--sb-error-text)'">
                              {{ tc.passed ? 'PASS' : 'FAIL' }}
                            </strong>
                          </div>
                        }
                      </div>
                    }
                  </div>
                </sb-study-card>
              }
            </div>
          </div>
        </div>
      }
    </sb-app-shell>
  `,
})
export class CoderArenaComponent implements OnInit, AfterViewInit, OnDestroy {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly curriculum = inject(CurriculumService);
  protected readonly auth = inject(AuthStore);

  @ViewChild('monacoHost') private monacoHost?: ElementRef<HTMLDivElement>;
  private monacoEditor: { getValue(): string; setValue(v: string): void; dispose(): void } | null = null;

  protected readonly loading = signal(true);
  protected readonly running = signal(false);
  protected readonly monacoReady = signal(false);
  protected readonly jdoodleConfigured = signal(true);
  protected readonly errorMessage = signal('');
  protected readonly remainingQuota = signal(30);
  protected readonly languages = signal<RuntimeLanguage[]>([]);
  protected readonly subjects = signal<SubjectSummary[]>([]);
  protected readonly selectedSubjectId = signal('');
  protected readonly activeChallenge = signal<ChallengePublic | null>(null);
  protected readonly latestResult = signal<SubmissionResult | null>(null);
  protected readonly submissions = signal<SubmissionResult[]>([]);
  protected readonly selectedLang = signal('java');

  protected sourceCode = '';
  protected customStdin = '';

  async ngOnInit(): Promise<void> {
    try {
      const [runtimes, subjs, subs] = await Promise.all([
        firstValueFrom(
          this.http.get<{ languages: RuntimeLanguage[]; remainingDailyQuota: number; jdoodleConfigured?: boolean }>('/api/coder-arena/runtimes')
        ),
        this.curriculum.listSubjects(),
        firstValueFrom(this.http.get<SubmissionResult[]>('/api/coder-arena/submissions')),
      ]);
      this.languages.set(runtimes.languages);
      this.remainingQuota.set(runtimes.remainingDailyQuota);
      this.jdoodleConfigured.set(runtimes.jdoodleConfigured ?? true);
      this.subjects.set(subjs);
      this.submissions.set(subs);
      if (subjs.length > 0) {
        await this.onSubjectChange(subjs[0].id);
      }
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.loading.set(false);
      queueMicrotask(() => void this.initMonaco());
    }
  }

  ngAfterViewInit(): void {
    if (!this.loading()) {
      void this.initMonaco();
    }
  }

  ngOnDestroy(): void {
    this.monacoEditor?.dispose();
  }

  private async initMonaco(): Promise<void> {
    if (!this.monacoHost?.nativeElement || this.monacoEditor) return;
    try {
      (window as unknown as { MonacoEnvironment?: unknown }).MonacoEnvironment = {
        getWorker: () =>
          new Worker(
            URL.createObjectURL(
              new Blob(['self.onmessage = function(){}'], { type: 'text/javascript' })
            )
          ),
      };
      const monaco = await import('monaco-editor');
      this.monacoEditor = monaco.editor.create(this.monacoHost.nativeElement, {
        value: this.sourceCode,
        language: 'java',
        theme: 'vs',
        minimap: { enabled: false },
        automaticLayout: true,
        fontSize: 13,
        lineHeight: 20,
        fontFamily: "'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace",
      });
      this.monacoReady.set(true);
    } catch {
      this.monacoReady.set(false);
    }
  }

  async onSubjectChange(subjectId: string): Promise<void> {
    this.selectedSubjectId.set(subjectId);
    const list = await firstValueFrom(
      this.http.get<ChallengePublic[]>(`/api/coder-arena/challenges?subjectId=${encodeURIComponent(subjectId)}`)
    );
    const ch = list[0] ?? null;
    this.activeChallenge.set(ch);
    if (ch) {
      const lang = ch.languageDefault || 'java';
      this.selectedLang.set(lang);
      this.sourceCode = ch.starterCode[lang] ?? '';
      this.customStdin = ch.sampleTestCases[0]?.stdin ?? '';
      this.monacoEditor?.setValue(this.sourceCode);
    }
  }

  protected onLanguageChange(lang: string): void {
    this.selectedLang.set(lang);
    const ch = this.activeChallenge();
    if (ch && ch.starterCode[lang]) {
      this.sourceCode = ch.starterCode[lang];
      this.monacoEditor?.setValue(this.sourceCode);
    }
  }

  async execute(runOnly: boolean): Promise<void> {
    const ch = this.activeChallenge();
    if (!ch || this.running()) return;

    const code = this.monacoEditor ? this.monacoEditor.getValue() : this.sourceCode;
    this.running.set(true);
    this.errorMessage.set('');
    try {
      await this.auth.ensureCsrfCookie();
      const res = await firstValueFrom(
        this.http.post<SubmissionResult>('/api/coder-arena/submit', {
          challengeId: ch.id,
          language: this.selectedLang(),
          sourceCode: code,
          customStdin: this.customStdin,
          runOnly,
        })
      );
      this.latestResult.set(res);
      this.remainingQuota.set(res.remainingDailyQuota);
      this.submissions.update((s) => [res, ...s]);
      await this.auth.restoreSession();
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.running.set(false);
    }
  }

  protected go(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
