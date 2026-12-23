import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { LucideAngularModule, Plus, Trash2, Calendar, ArrowRight } from 'lucide-angular';
import { AuthStore } from '../../core/auth/auth.store';
import { extractApiErrorMessage } from '../../core/http/api.interceptor';
import {
  AppShellComponent,
  ConfirmationDialogComponent,
  EmptyStateComponent,
  LoadingStateComponent,
  PageHeaderComponent,
  PrimaryButtonComponent,
  SecondaryButtonComponent,
  StudyCardComponent,
} from '../../shared/ui';
import { CurriculumService, SubjectSummary } from './curriculum.service';

@Component({
  selector: 'app-subjects',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    LucideAngularModule,
    AppShellComponent,
    PageHeaderComponent,
    StudyCardComponent,
    PrimaryButtonComponent,
    SecondaryButtonComponent,
    EmptyStateComponent,
    LoadingStateComponent,
    ConfirmationDialogComponent,
  ],
  template: `
    <sb-app-shell
      pageTitle="My Subjects"
      [displayName]="auth.user()?.displayName || 'Student'"
      [examGoal]="auth.user()?.examGoal || ''"
      [xp]="auth.user()?.xp ?? 0"
      [streak]="auth.user()?.currentStreak ?? 0"
      (logoutRequested)="auth.logout()"
    >
      <sb-page-header
        eyebrow="Learning"
        title="My Subjects"
        subtitle="Organize your courses, exam dates, and progress in one place."
      >
        <div actions>
          <sb-primary-button size="sm" (clicked)="showForm.set(!showForm())">
            <lucide-icon [img]="PlusIcon" class="w-4 h-4" aria-hidden="true" />
            <span>{{ showForm() ? 'Close Form' : 'New Subject' }}</span>
          </sb-primary-button>
        </div>
      </sb-page-header>

      <div class="space-y-6">
        @if (errorMessage()) {
          <div
            class="rounded-xl border px-4 py-3 text-sm"
            style="background-color: var(--sb-error-bg); border-color: var(--sb-error-border); color: var(--sb-error-text);"
            role="alert"
          >
            {{ errorMessage() }}
          </div>
        }

        @if (showForm()) {
          <sb-study-card variant="soft" title="Create a new subject" subtitle="Add your course details and optional target exam date">
            <form [formGroup]="form" (ngSubmit)="createSubject()" class="grid grid-cols-1 md:grid-cols-3 gap-4">
              <div class="md:col-span-1">
                <label for="subj-name" class="block text-sm font-medium mb-1.5">Subject name</label>
                <input
                  id="subj-name"
                  type="text"
                  formControlName="name"
                  placeholder="e.g., Operating Systems"
                  class="w-full px-3.5 py-2.5 rounded-xl border text-sm outline-none"
                  style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text);"
                />
              </div>

              <div>
                <label for="subj-code" class="block text-sm font-medium mb-1.5">Course code (optional)</label>
                <input
                  id="subj-code"
                  type="text"
                  formControlName="code"
                  placeholder="e.g., CS402"
                  class="w-full px-3.5 py-2.5 rounded-xl border text-sm outline-none"
                  style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text);"
                />
              </div>

              <div>
                <label for="subj-date" class="block text-sm font-medium mb-1.5">Target exam date (optional)</label>
                <input
                  id="subj-date"
                  type="date"
                  formControlName="targetExamDate"
                  class="w-full px-3.5 py-2.5 rounded-xl border text-sm outline-none"
                  style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text);"
                />
              </div>

              <div class="md:col-span-3 flex justify-end gap-2.5 pt-1">
                <sb-secondary-button tone="neutral" size="sm" (clicked)="showForm.set(false)">
                  Cancel
                </sb-secondary-button>
                <sb-primary-button type="submit" size="sm" [loading]="creating()">
                  Create Subject
                </sb-primary-button>
              </div>
            </form>
          </sb-study-card>
        }

        @if (loading()) {
          <sb-loading-state label="Loading your subjects..." />
        } @else if (subjects().length === 0) {
          <sb-empty-state
            title="No subjects yet"
            description="Create your first subject to upload your syllabus PDF and generate a topic roadmap."
            character="manii"
            pose="explaining"
            expression="warm"
            actionLabel="Create Your First Subject"
            (action)="showForm.set(true)"
          />
        } @else {
          <div class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
            @for (subj of subjects(); track subj.id) {
              <sb-study-card [title]="subj.name" [subtitle]="subj.code || 'Course'" [interactive]="true">
                <div cardHeaderAction>
                  <button
                    type="button"
                    class="p-1.5 rounded-lg border-0 bg-transparent cursor-pointer"
                    style="color: var(--sb-muted);"
                    aria-label="Delete subject"
                    (click)="pendingDelete.set(subj)"
                  >
                    <lucide-icon [img]="TrashIcon" class="w-4 h-4" />
                  </button>
                </div>

                <div class="space-y-4">
                  <div class="flex flex-wrap items-center gap-3 text-xs" style="color: var(--sb-muted);">
                    <span>{{ subj.unitCount }} units · {{ subj.topicCount }} topics</span>
                    @if (subj.targetExamDate) {
                      <span class="inline-flex items-center gap-1">
                        <lucide-icon [img]="CalendarIcon" class="w-3.5 h-3.5" aria-hidden="true" />
                        {{ subj.targetExamDate }}
                      </span>
                    }
                  </div>

                  <div class="flex items-center justify-between gap-2 pt-1">
                    <sb-secondary-button size="sm" tone="neutral" (clicked)="go('/syllabus?subjectId=' + subj.id)">
                      Upload Syllabus
                    </sb-secondary-button>
                    <sb-secondary-button size="sm" tone="lavender" (clicked)="go('/subjects/' + subj.id)">
                      <span>Open</span>
                      <lucide-icon [img]="ArrowIcon" class="w-3.5 h-3.5" aria-hidden="true" />
                    </sb-secondary-button>
                  </div>
                </div>
              </sb-study-card>
            }
          </div>
        }
      </div>

      <sb-confirmation-dialog
        [open]="pendingDelete() !== null"
        title="Delete subject?"
        [message]="'This permanently removes ' + (pendingDelete()?.name || 'this subject') + ' along with its units, topics, and documents.'"
        confirmLabel="Delete Subject"
        [danger]="true"
        [busy]="deleting()"
        (confirmed)="confirmDelete()"
        (cancelled)="pendingDelete.set(null)"
      />
    </sb-app-shell>
  `,
})
export class SubjectsComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly router = inject(Router);
  private readonly curriculum = inject(CurriculumService);
  protected readonly auth = inject(AuthStore);

  protected readonly PlusIcon = Plus;
  protected readonly TrashIcon = Trash2;
  protected readonly CalendarIcon = Calendar;
  protected readonly ArrowIcon = ArrowRight;

  protected readonly subjects = signal<SubjectSummary[]>([]);
  protected readonly loading = signal(true);
  protected readonly showForm = signal(false);
  protected readonly creating = signal(false);
  protected readonly deleting = signal(false);
  protected readonly pendingDelete = signal<SubjectSummary | null>(null);
  protected readonly errorMessage = signal('');

  protected readonly form = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(160)]],
    code: ['', [Validators.maxLength(40)]],
    targetExamDate: [''],
  });

  async ngOnInit(): Promise<void> {
    await this.refresh();
  }

  async refresh(): Promise<void> {
    this.loading.set(true);
    this.errorMessage.set('');
    try {
      this.subjects.set(await this.curriculum.listSubjects());
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.loading.set(false);
    }
  }

  async createSubject(): Promise<void> {
    this.form.markAllAsTouched();
    if (this.form.invalid) return;

    this.creating.set(true);
    this.errorMessage.set('');
    try {
      const val = this.form.getRawValue();
      await this.curriculum.createSubject({
        name: val.name,
        code: val.code || null,
        targetExamDate: val.targetExamDate || null,
      });
      this.form.reset();
      this.showForm.set(false);
      await this.refresh();
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.creating.set(false);
    }
  }

  async confirmDelete(): Promise<void> {
    const target = this.pendingDelete();
    if (!target) return;

    this.deleting.set(true);
    try {
      await this.curriculum.deleteSubject(target.id);
      this.pendingDelete.set(null);
      await this.refresh();
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.deleting.set(false);
    }
  }

  protected go(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
