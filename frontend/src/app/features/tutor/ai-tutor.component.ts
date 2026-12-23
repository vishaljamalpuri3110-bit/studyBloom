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
  MarkdownViewComponent,
  MascotMessageComponent,
  MermaidViewerComponent,
  PageHeaderComponent,
  PrimaryButtonComponent,
  StudyCardComponent,
} from '../../shared/ui';
import { CurriculumService, SubjectSummary } from '../curriculum/curriculum.service';

interface Citation {
  filename: string;
  pageNumber: number;
  excerpt: string;
}

interface TutorConversation {
  id: string;
  subjectId: string;
  topicId: string | null;
  mode: 'EXPLAIN' | 'SOCRATIC';
  title: string;
  updatedAt: string;
}

interface TutorMessage {
  id: string;
  sender: 'STUDENT' | 'TUTOR';
  content: string;
  citations: Citation[];
  mermaidSyntax: string | null;
  aiSource: string;
  createdAt: string;
}

@Component({
  selector: 'app-ai-tutor',
  standalone: true,
  imports: [
    FormsModule,
    AppShellComponent,
    PageHeaderComponent,
    StudyCardComponent,
    PrimaryButtonComponent,
    MascotMessageComponent,
    EmptyStateComponent,
    LoadingStateComponent,
    MermaidViewerComponent,
    MarkdownViewComponent,
  ],
  template: `
    <sb-app-shell
      pageTitle="AI Tutor"
      [displayName]="auth.user()?.displayName || 'Student'"
      [examGoal]="auth.user()?.examGoal || ''"
      [xp]="auth.user()?.xp ?? 0"
      [streak]="auth.user()?.currentStreak ?? 0"
      (logoutRequested)="auth.logout()"
    >
      <sb-page-header
        title="AI Tutor"
        subtitle="Ask questions grounded in your uploaded notes. Switch between structured Explain Mode and guided Socratic Mode."
      />

      @if (loading()) {
        <sb-loading-state label="Loading your tutor sessions..." />
      } @else if (subjects().length === 0) {
        <sb-empty-state
          title="Create a subject first"
          description="Upload your syllabus and notes so Manii can teach using exact citations from your material."
          character="manii"
          pose="thinking"
          expression="curious"
          actionLabel="Go to Subjects"
          (action)="go('/subjects')"
        />
      } @else {
        <div class="space-y-6">
          <sb-mascot-message
            character="manii"
            pose="thinking"
            expression="curious"
            size="sm"
            message="Answers prioritize your uploaded PDFs with filename and page citations, and state honestly when your notes do not cover a topic."
          />

          @if (!aiAvailable()) {
            <div
              class="rounded-xl border px-4 py-3 text-sm"
              style="background-color: var(--sb-warning-bg); border-color: var(--sb-warning-border); color: var(--sb-warning-text);"
              role="status"
            >
              Gemini API credentials are not configured on the backend. Add <code>GEMINI_API_KEY</code> to enable synthesized AI Tutor explanations.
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

          <div class="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
            <sb-study-card class="lg:col-span-3" variant="soft" title="Session Setup" subtitle="Subject, mode & history">
              <div class="space-y-3.5">
                <div>
                  <label for="tutor-subj" class="block text-xs font-medium mb-1">Subject</label>
                  <select
                    id="tutor-subj"
                    class="sb-input"
                    [(ngModel)]="selectedSubjectId"
                  >
                    @for (s of subjects(); track s.id) {
                      <option [value]="s.id">{{ s.name }}</option>
                    }
                  </select>
                </div>

                <div>
                  <span class="block text-xs font-medium mb-1.5">Tutor Mode</span>
                  <div class="grid grid-cols-2 gap-2">
                    <button
                      type="button"
                      class="py-2 rounded-xl border text-xs font-semibold cursor-pointer transition-colors"
                      [style.background-color]="mode() === 'EXPLAIN' ? 'var(--sb-lavender)' : 'var(--sb-surface)'"
                      [style.border-color]="mode() === 'EXPLAIN' ? 'var(--sb-primary)' : 'var(--sb-border)'"
                      [style.color]="mode() === 'EXPLAIN' ? 'var(--sb-primary-hover)' : 'var(--sb-text)'"
                      (click)="mode.set('EXPLAIN')"
                    >
                      Explain Mode
                    </button>
                    <button
                      type="button"
                      class="py-2 rounded-xl border text-xs font-semibold cursor-pointer transition-colors"
                      [style.background-color]="mode() === 'SOCRATIC' ? 'var(--sb-lavender)' : 'var(--sb-surface)'"
                      [style.border-color]="mode() === 'SOCRATIC' ? 'var(--sb-primary)' : 'var(--sb-border)'"
                      [style.color]="mode() === 'SOCRATIC' ? 'var(--sb-primary-hover)' : 'var(--sb-text)'"
                      (click)="mode.set('SOCRATIC')"
                    >
                      Socratic Mode
                    </button>
                  </div>
                </div>

                <sb-primary-button size="sm" [fullWidth]="true" [loading]="creating()" (clicked)="startNewChat()">
                  New Conversation
                </sb-primary-button>

                @if (conversations().length > 0) {
                  <div class="pt-4 border-t space-y-1" style="border-color: var(--sb-border);">
                    <p class="sb-label text-xs mb-2">Recent Chats</p>
                    <div class="space-y-1 max-h-72 overflow-y-auto sb-slim-scroll pr-0.5">
                      @for (c of conversations(); track c.id) {
                        <button
                          type="button"
                          class="w-full text-left px-3 py-2.5 rounded-xl border text-xs cursor-pointer truncate transition-colors"
                          [style.background-color]="activeConv()?.id === c.id ? 'var(--sb-lavender)' : 'transparent'"
                          [style.border-color]="activeConv()?.id === c.id ? 'var(--sb-info-border)' : 'transparent'"
                          [style.color]="activeConv()?.id === c.id ? 'var(--sb-primary-hover)' : 'var(--sb-muted)'"
                          [style.font-weight]="activeConv()?.id === c.id ? '600' : '500'"
                          (click)="selectConversation(c)"
                        >
                          {{ c.title }} · {{ c.mode === 'SOCRATIC' ? 'Socratic' : 'Explain' }}
                        </button>
                      }
                    </div>
                  </div>
                }
              </div>
            </sb-study-card>

            <sb-study-card
              class="lg:col-span-9"
              [title]="activeConv()?.title || 'Ask a Question'"
              [subtitle]="mode() === 'SOCRATIC' ? 'Socratic Mode · Guided questioning' : 'Explain Mode · Detailed grounded walkthrough'"
            >
              <div class="space-y-5">
                <div class="max-h-[68vh] overflow-y-auto sb-slim-scroll space-y-5 pr-2">
                  @if (messages().length === 0) {
                    <div class="rounded-2xl border p-6 text-sm space-y-2" style="background-color: var(--sb-background); border-color: var(--sb-border);">
                      <p class="font-semibold text-[0.95rem]">Start studying with Manii</p>
                      <p class="text-sm leading-relaxed" style="color: var(--sb-muted);">
                        Ask about any concept from your uploaded syllabus or lecture PDFs. Toggle "Include Mermaid diagram" below when a flowchart or sequence diagram would clarify the steps.
                      </p>
                    </div>
                  } @else {
                    @for (m of messages(); track m.id) {
                      <div
                        class="rounded-2xl text-sm space-y-4"
                        [class]="m.sender === 'STUDENT' ? 'p-4 sm:p-5 border' : 'p-5 sm:p-6 border-l-[3px]'"
                        [style.background-color]="m.sender === 'STUDENT' ? 'var(--sb-surface-muted)' : 'var(--sb-background)'"
                        [style.border-color]="m.sender === 'STUDENT' ? 'var(--sb-border)' : (m.aiSource === 'UNAVAILABLE' ? 'var(--sb-warning-border)' : 'var(--sb-primary)')"
                      >
                        <div class="flex flex-wrap items-center justify-between gap-2 pb-2.5 border-b" style="border-color: rgba(234, 228, 236, 0.7);">
                          <span class="text-xs font-semibold tracking-[0.01em]" style="color: var(--sb-primary-hover);">
                            {{ m.sender === 'STUDENT' ? 'You' : 'Manii · Study Tutor' }}
                          </span>
                          @if (m.sender === 'TUTOR' && m.citations.length > 0) {
                            <span
                              class="rounded-full px-2.5 py-0.5 text-[11px] font-medium"
                              style="background-color: var(--sb-sage-soft); color: var(--sb-sage);"
                            >
                              Grounded in your notes
                            </span>
                          }
                        </div>

                        @if (m.sender === 'STUDENT') {
                          <p class="whitespace-pre-line text-[0.95rem] leading-relaxed font-medium">{{ m.content }}</p>
                        } @else {
                          <sb-markdown-view [content]="m.content" />
                        }

                        @if (m.mermaidSyntax) {
                          <div class="pt-3">
                            <sb-mermaid-viewer [syntax]="m.mermaidSyntax" />
                          </div>
                        }

                        @if (m.citations.length > 0) {
                          <div class="pt-4 border-t space-y-2.5" style="border-color: var(--sb-border);">
                            <p class="sb-label text-xs font-semibold">Grounded Sources</p>
                            <div class="flex flex-wrap gap-2">
                              @for (cit of m.citations; track $index) {
                                <details class="group">
                                  <summary
                                    class="list-none cursor-pointer px-3 py-1.5 rounded-full text-xs border select-none hover:bg-white transition-colors"
                                    style="background-color: var(--sb-lavender); border-color: var(--sb-info-border); color: var(--sb-primary-hover);"
                                  >
                                    {{ cit.filename }} · p. {{ cit.pageNumber }}
                                  </summary>
                                  <p
                                    class="mt-2 mb-1 max-w-xl rounded-xl border p-3 text-xs leading-relaxed"
                                    style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-muted);"
                                  >
                                    "{{ cit.excerpt }}"
                                  </p>
                                </details>
                              }
                            </div>
                          </div>
                        }
                      </div>
                    }
                  }
                </div>

                @if (messages().length > 0) {
                  <div class="flex flex-wrap gap-2">
                    <button
                      type="button"
                      class="rounded-full border px-3 py-1 text-xs font-medium cursor-pointer hover:bg-[var(--sb-lavender)]/40 transition-colors"
                      style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text);"
                      [disabled]="sending()"
                      (click)="quickFollowUp('Can you explain that more simply with an everyday analogy?')"
                    >
                      Explain more simply
                    </button>
                    <button
                      type="button"
                      class="rounded-full border px-3 py-1 text-xs font-medium cursor-pointer hover:bg-[var(--sb-lavender)]/40 transition-colors"
                      style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text);"
                      [disabled]="sending()"
                      (click)="quickFollowUp('Walk through one worked exam-style example step by step.')"
                    >
                      Show worked example
                    </button>
                    <button
                      type="button"
                      class="rounded-full border px-3 py-1 text-xs font-medium cursor-pointer hover:bg-[var(--sb-lavender)]/40 transition-colors"
                      style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text);"
                      [disabled]="sending()"
                      (click)="quickFollowUp('What exam traps or edge cases should I watch out for here?')"
                    >
                      Exam pitfalls
                    </button>
                  </div>
                }

                <div class="pt-3 border-t space-y-2.5" style="border-color: var(--sb-border);">
                  <textarea
                    rows="3"
                    [(ngModel)]="questionText"
                    placeholder="Ask about a concept, formula, proof, or past-paper question..."
                    class="sb-input"
                  ></textarea>

                  <div class="flex flex-wrap items-center justify-between gap-3">
                    <label class="inline-flex items-center gap-2 text-xs cursor-pointer" style="color: var(--sb-muted);">
                      <input type="checkbox" [(ngModel)]="includeDiagram" />
                      <span>Include Mermaid diagram when helpful</span>
                    </label>
                    <sb-primary-button size="sm" [loading]="sending()" [disabled]="!questionText.trim()" (clicked)="send()">
                      Send Message
                    </sb-primary-button>
                  </div>
                </div>
              </div>
            </sb-study-card>
          </div>
        </div>
      }
    </sb-app-shell>
  `,
})
export class AiTutorComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly curriculum = inject(CurriculumService);
  protected readonly auth = inject(AuthStore);

  protected readonly loading = signal(true);
  protected readonly creating = signal(false);
  protected readonly sending = signal(false);
  protected readonly aiAvailable = signal(true);
  protected readonly errorMessage = signal('');
  protected readonly subjects = signal<SubjectSummary[]>([]);
  protected readonly conversations = signal<TutorConversation[]>([]);
  protected readonly activeConv = signal<TutorConversation | null>(null);
  protected readonly messages = signal<TutorMessage[]>([]);
  protected readonly mode = signal<'EXPLAIN' | 'SOCRATIC'>('EXPLAIN');

  protected selectedSubjectId = '';
  protected questionText = '';
  protected includeDiagram = true;

  async ngOnInit(): Promise<void> {
    try {
      const [subjs, convs, statusRes] = await Promise.all([
        this.curriculum.listSubjects(),
        firstValueFrom(this.http.get<TutorConversation[]>('/api/tutor/conversations')),
        firstValueFrom(this.http.get<{ aiAvailable: boolean }>('/api/tutor/status')).catch(() => ({ aiAvailable: true })),
      ]);
      this.aiAvailable.set(statusRes.aiAvailable);
      this.subjects.set(subjs);
      if (subjs.length > 0) this.selectedSubjectId = subjs[0].id;
      this.conversations.set(convs);
      if (convs.length > 0) {
        await this.selectConversation(convs[0]);
      }
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.loading.set(false);
    }
  }

  async startNewChat(): Promise<void> {
    if (!this.selectedSubjectId) return;
    this.creating.set(true);
    this.errorMessage.set('');
    try {
      await this.auth.ensureCsrfCookie();
      const conv = await firstValueFrom(
        this.http.post<TutorConversation>('/api/tutor/conversations', {
          subjectId: this.selectedSubjectId,
          mode: this.mode(),
        })
      );
      this.conversations.update((list) => [conv, ...list]);
      this.activeConv.set(conv);
      this.messages.set([]);
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.creating.set(false);
    }
  }

  async selectConversation(conv: TutorConversation): Promise<void> {
    this.activeConv.set(conv);
    this.selectedSubjectId = conv.subjectId;
    this.mode.set(conv.mode);
    this.messages.set(
      await firstValueFrom(this.http.get<TutorMessage[]>(`/api/tutor/conversations/${conv.id}/messages`))
    );
  }

  async quickFollowUp(prompt: string): Promise<void> {
    this.questionText = prompt;
    await this.send();
  }

  async send(): Promise<void> {
    const content = this.questionText.trim();
    if (!content || this.sending()) return;

    if (!this.activeConv()) {
      await this.startNewChat();
    }
    const conv = this.activeConv();
    if (!conv) return;

    this.sending.set(true);
    this.errorMessage.set('');
    try {
      await this.auth.ensureCsrfCookie();
      await firstValueFrom(
        this.http.post<TutorMessage>(`/api/tutor/conversations/${conv.id}/messages`, {
          content,
          mode: this.mode(),
          includeDiagram: this.includeDiagram,
        })
      );
      this.questionText = '';
      this.messages.set(
        await firstValueFrom(this.http.get<TutorMessage[]>(`/api/tutor/conversations/${conv.id}/messages`))
      );
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.sending.set(false);
    }
  }

  protected go(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
