import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { AuthStore } from '../../core/auth/auth.store';
import { FeatureFlagsService } from '../../core/features/feature-flags.service';
import { extractApiErrorMessage } from '../../core/http/api.interceptor';
import { NotificationTone } from '../../core/preferences/preferences.store';
import {
  AppShellComponent,
  ConfirmationDialogComponent,
  PageHeaderComponent,
  PrimaryButtonComponent,
  SecondaryButtonComponent,
  StudyCardComponent,
} from '../../shared/ui';

@Component({
  selector: 'app-settings',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    AppShellComponent,
    PageHeaderComponent,
    StudyCardComponent,
    PrimaryButtonComponent,
    SecondaryButtonComponent,
    ConfirmationDialogComponent,
  ],
  template: `
    <sb-app-shell
      pageTitle="Settings"
      [displayName]="auth.user()?.displayName || 'Student'"
      [examGoal]="auth.user()?.examGoal || ''"
      [xp]="auth.user()?.xp ?? 0"
      [streak]="auth.user()?.currentStreak ?? 0"
      (logoutRequested)="auth.logout()"
    >
      <sb-page-header
        eyebrow="Comfort & Account"
        title="Settings"
        subtitle="Control motion comfort, companion artwork visibility, optional modules, and account lifecycle."
      />

      <div class="space-y-6 max-w-2xl">
        <sb-study-card title="Study Experience" subtitle="Saved to your student profile">
          @if (savedMessage()) {
            <div
              class="mb-4 rounded-xl border px-3.5 py-2.5 text-sm"
              style="background-color: var(--sb-success-bg); border-color: var(--sb-success-border); color: var(--sb-success-text);"
              role="status"
            >
              {{ savedMessage() }}
            </div>
          }
          @if (errorMessage()) {
            <div
              class="mb-4 rounded-xl border px-3.5 py-2.5 text-sm"
              style="background-color: var(--sb-error-bg); border-color: var(--sb-error-border); color: var(--sb-error-text);"
              role="alert"
            >
              {{ errorMessage() }}
            </div>
          }

          <form [formGroup]="form" (ngSubmit)="savePreferences()" class="space-y-5">
            <div>
              <span class="block text-sm font-medium mb-2">Notification tone</span>
              <div class="grid grid-cols-3 gap-2.5">
                @for (tone of tones; track tone.value) {
                  <button
                    type="button"
                    class="px-3 py-2 rounded-xl border text-xs font-medium cursor-pointer transition-colors"
                    [style.background-color]="form.controls.preferredTone.value === tone.value ? 'var(--sb-lavender)' : 'var(--sb-surface)'"
                    [style.border-color]="form.controls.preferredTone.value === tone.value ? 'var(--sb-primary)' : 'var(--sb-border)'"
                    [style.color]="'var(--sb-text)'"
                    (click)="form.controls.preferredTone.setValue(tone.value)"
                  >
                    {{ tone.label }}
                  </button>
                }
              </div>
            </div>

            <label class="flex items-start gap-3 cursor-pointer">
              <input type="checkbox" formControlName="reducedMotion" class="mt-1" />
              <span>
                <span class="block text-sm font-medium">Reduced motion</span>
                <span class="block text-xs" style="color: var(--sb-muted);">
                  Minimizes transitions and progress ring animations across StudyBloom.
                </span>
              </span>
            </label>

            <label class="flex items-start gap-3 cursor-pointer">
              <input type="checkbox" formControlName="hideCharacters" class="mt-1" />
              <span>
                <span class="block text-sm font-medium">Hide companion illustrations</span>
                <span class="block text-xs" style="color: var(--sb-muted);">
                  Keep a distraction-free text-focused workspace while preserving all study tools.
                </span>
              </span>
            </label>

            <div class="flex justify-end">
              <sb-primary-button type="submit" [loading]="saving()">
                Save Preferences
              </sb-primary-button>
            </div>
          </form>
        </sb-study-card>

        <sb-study-card title="Workspace Navigation" subtitle="Keep sidebar focused on core study workflows">
          <label class="flex items-start gap-3 cursor-pointer">
            <input
              type="checkbox"
              class="mt-1"
              [checked]="flags.experimentalEnabled()"
              (change)="toggleExperimental($event)"
            />
            <span>
              <span class="block text-sm font-medium">Show optional &amp; experimental modules</span>
              <span class="block text-xs" style="color: var(--sb-muted);">
                Reveals Peer Battle, Viva Simulator, Handwritten OCR, and YouTube Notes in navigation when needed.
              </span>
            </span>
          </label>
        </sb-study-card>

        <sb-study-card title="Delete Account" subtitle="Permanently remove your student account and study data">
          <p class="text-sm m-0 mb-4" style="color: var(--sb-muted);">
            This permanently deletes your profile, uploaded documents, mastery records, and study plans. This action cannot be undone.
          </p>
          <sb-secondary-button tone="danger" (clicked)="deleteConfirmOpen.set(true)">
            Delete My Account
          </sb-secondary-button>
        </sb-study-card>
      </div>

      <sb-confirmation-dialog
        [open]="deleteConfirmOpen()"
        title="Delete your StudyBloom account?"
        message="All of your subjects, notes, flashcards, and progress history will be permanently erased."
        confirmLabel="Delete Account"
        [danger]="true"
        [busy]="deleting()"
        (confirmed)="confirmDelete()"
        (cancelled)="deleteConfirmOpen.set(false)"
      />
    </sb-app-shell>
  `,
})
export class SettingsComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  protected readonly auth = inject(AuthStore);
  protected readonly flags = inject(FeatureFlagsService);

  protected readonly saving = signal(false);
  protected readonly deleting = signal(false);
  protected readonly deleteConfirmOpen = signal(false);
  protected readonly savedMessage = signal('');
  protected readonly errorMessage = signal('');

  protected readonly tones: Array<{ value: NotificationTone; label: string }> = [
    { value: 'FRIENDLY', label: 'Friendly' },
    { value: 'QUIET', label: 'Quiet' },
    { value: 'PLAYFUL', label: 'Playful' },
  ];

  protected readonly form = this.fb.nonNullable.group({
    preferredTone: ['FRIENDLY' as NotificationTone],
    reducedMotion: [false],
    hideCharacters: [false],
  });

  ngOnInit(): void {
    const u = this.auth.user();
    if (u) {
      this.form.patchValue({
        preferredTone: u.preferredTone,
        reducedMotion: u.reducedMotion,
        hideCharacters: u.hideCharacters,
      });
    }
  }

  protected toggleExperimental(event: Event): void {
    const checked = (event.target as HTMLInputElement).checked;
    this.flags.setExperimentalEnabled(checked);
    this.savedMessage.set(
      checked ? 'Optional & experimental modules enabled in navigation.' : 'Optional modules hidden to keep workspace focused.'
    );
  }

  async savePreferences(): Promise<void> {
    this.saving.set(true);
    this.savedMessage.set('');
    this.errorMessage.set('');
    try {
      await this.auth.updatePreferences(this.form.getRawValue());
      this.savedMessage.set('Preferences saved.');
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.saving.set(false);
    }
  }

  async confirmDelete(): Promise<void> {
    this.deleting.set(true);
    try {
      await this.auth.deleteAccount();
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
      this.deleteConfirmOpen.set(false);
    } finally {
      this.deleting.set(false);
    }
  }
}
