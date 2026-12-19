import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthStore } from '../../core/auth/auth.store';
import { extractApiErrorMessage } from '../../core/http/api.interceptor';
import { NotificationTone } from '../../core/preferences/preferences.store';
import {
  BRAND_LOGO_LIGHT,
  PrimaryButtonComponent,
  SecondaryButtonComponent,
  resolveCompanionAsset,
} from '../../shared/ui';

@Component({
  selector: 'app-onboarding',
  standalone: true,
  imports: [ReactiveFormsModule, PrimaryButtonComponent, SecondaryButtonComponent],
  template: `
    <div
      class="min-h-screen flex items-center justify-center p-4 sm:p-8"
      style="background-color: var(--sb-background); color: var(--sb-text);"
    >
      <div
        class="w-full max-w-3xl rounded-2xl border p-6 sm:p-10 grid grid-cols-1 md:grid-cols-5 gap-8 items-center"
        style="background-color: var(--sb-surface); border-color: var(--sb-border); box-shadow: var(--sb-shadow-sm);"
      >
        <div class="md:col-span-2 flex flex-col items-start gap-4">
          <div class="flex items-center gap-2.5">
            <img [src]="logoSrc" alt="StudyBloom logo" class="w-9 h-9 rounded-full object-contain" />
            <span class="text-sm font-semibold">StudyBloom</span>
          </div>

          <h1 class="sb-page-title m-0">Personalize your study space</h1>
          <p class="text-sm m-0 leading-relaxed" style="color: var(--sb-muted);">
            Tell Anni what exam or coursework you are preparing for so your daily planner and reminders match your pace.
          </p>

          @if (!anniFailed()) {
            <img
              [src]="anniSrc"
              alt="Anni welcoming you"
              class="h-44 w-auto object-contain self-center md:self-start select-none"
              (error)="anniFailed.set(true)"
            />
          }
        </div>

        <form [formGroup]="form" (ngSubmit)="submit()" class="md:col-span-3 space-y-4">
          @if (errorMessage()) {
            <div
              class="rounded-xl border px-3.5 py-2.5 text-sm"
              style="background-color: var(--sb-error-bg); border-color: var(--sb-error-border); color: var(--sb-error-text);"
              role="alert"
            >
              {{ errorMessage() }}
            </div>
          }

          <div>
            <label for="onb-name" class="block text-sm font-medium mb-1.5">What should we call you?</label>
            <input
              id="onb-name"
              type="text"
              formControlName="displayName"
              class="w-full px-3.5 py-2.5 rounded-xl border text-sm outline-none"
              style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text);"
            />
          </div>

          <div>
            <label for="onb-goal" class="block text-sm font-medium mb-1.5">Exam or semester goal</label>
            <input
              id="onb-goal"
              type="text"
              formControlName="examGoal"
              placeholder="e.g., Semester 5 Finals, GATE CS 2027, MCAT"
              class="w-full px-3.5 py-2.5 rounded-xl border text-sm outline-none"
              style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text);"
            />
            @if (form.controls.examGoal.touched && form.controls.examGoal.invalid) {
              <p class="text-xs mt-1 m-0" style="color: var(--sb-error-text);">Enter your study or exam goal.</p>
            }
          </div>

          <div>
            <label for="onb-minutes" class="block text-sm font-medium mb-1.5">
              Daily study target (minutes)
            </label>
            <input
              id="onb-minutes"
              type="number"
              min="15"
              max="600"
              formControlName="dailyStudyMinutes"
              class="w-full px-3.5 py-2.5 rounded-xl border text-sm outline-none"
              style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text);"
            />
          </div>

          <div>
            <span class="block text-sm font-medium mb-2">Notification &amp; companion tone</span>
            <div class="grid grid-cols-3 gap-2">
              @for (tone of tones; track tone.value) {
                <button
                  type="button"
                  class="px-3 py-2 rounded-xl border text-xs font-medium cursor-pointer text-center transition-colors"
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

          <div class="pt-2 flex flex-wrap items-center justify-between gap-3">
            <sb-secondary-button tone="neutral" size="sm" (clicked)="auth.logout()">
              Sign out
            </sb-secondary-button>
            <sb-primary-button type="submit" [loading]="submitting()">
              Enter StudyBloom
            </sb-primary-button>
          </div>
        </form>
      </div>
    </div>
  `,
})
export class OnboardingComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  protected readonly auth = inject(AuthStore);
  private readonly router = inject(Router);

  protected readonly logoSrc = BRAND_LOGO_LIGHT;
  protected readonly anniSrc = resolveCompanionAsset('anni', 'welcome', 'happy', 'portrait');
  protected readonly anniFailed = signal(false);
  protected readonly submitting = signal(false);
  protected readonly errorMessage = signal('');

  protected readonly tones: Array<{ value: NotificationTone; label: string }> = [
    { value: 'FRIENDLY', label: 'Friendly' },
    { value: 'QUIET', label: 'Quiet' },
    { value: 'PLAYFUL', label: 'Playful' },
  ];

  protected readonly form = this.fb.nonNullable.group({
    displayName: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(120)]],
    examGoal: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(160)]],
    dailyStudyMinutes: [60, [Validators.required, Validators.min(15), Validators.max(600)]],
    preferredTone: ['FRIENDLY' as NotificationTone, [Validators.required]],
  });

  ngOnInit(): void {
    const user = this.auth.user();
    if (user) {
      if (user.onboardingCompleted) {
        void this.router.navigateByUrl('/dashboard');
        return;
      }
      this.form.patchValue({
        displayName: user.displayName || '',
        examGoal: user.examGoal || '',
        dailyStudyMinutes: user.dailyStudyMinutes || 60,
        preferredTone: user.preferredTone || 'FRIENDLY',
      });
    }
  }

  async submit(): Promise<void> {
    this.form.markAllAsTouched();
    if (this.form.invalid) return;

    this.submitting.set(true);
    this.errorMessage.set('');
    try {
      await this.auth.completeOnboarding(this.form.getRawValue());
      await this.router.navigateByUrl('/dashboard');
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err, 'Could not save onboarding details.'));
    } finally {
      this.submitting.set(false);
    }
  }
}
