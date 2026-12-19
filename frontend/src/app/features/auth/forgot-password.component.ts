import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthStore } from '../../core/auth/auth.store';
import { extractApiErrorMessage } from '../../core/http/api.interceptor';
import { PrimaryButtonComponent } from '../../shared/ui';
import { AuthShellComponent } from './auth-shell.component';

@Component({
  selector: 'app-forgot-password',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, AuthShellComponent, PrimaryButtonComponent],
  template: `
    <app-auth-shell
      headline="Recover your StudyBloom access."
      subtext="Enter your registered student email and we will send a time-limited password reset link."
    >
      <h2 class="sb-section-title m-0 mb-1">Forgot password</h2>
      <p class="sb-label m-0 mb-6">Reset links remain valid for 30 minutes.</p>

      @if (successMessage()) {
        <div
          class="mb-4 rounded-xl border px-3.5 py-2.5 text-sm"
          style="background-color: var(--sb-success-bg); border-color: var(--sb-success-border); color: var(--sb-success-text);"
          role="status"
        >
          {{ successMessage() }}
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

      <form [formGroup]="form" (ngSubmit)="submit()" class="space-y-4">
        <div>
          <label for="forgot-email" class="block text-sm font-medium mb-1.5">Email</label>
          <input
            id="forgot-email"
            type="email"
            formControlName="email"
            autocomplete="email"
            placeholder="you@university.edu"
            class="w-full px-3.5 py-2.5 rounded-xl border text-sm outline-none"
            style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text);"
          />
          @if (form.controls.email.touched && form.controls.email.invalid) {
            <p class="text-xs mt-1 m-0" style="color: var(--sb-error-text);">Enter a valid email address.</p>
          }
        </div>

        <sb-primary-button type="submit" [fullWidth]="true" [loading]="submitting()">
          Send Reset Link
        </sb-primary-button>
      </form>

      <p class="text-sm text-center m-0 mt-6">
        <a routerLink="/login" class="font-medium no-underline" style="color: var(--sb-primary);">
          Back to sign in
        </a>
      </p>
    </app-auth-shell>
  `,
})
export class ForgotPasswordComponent {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthStore);

  protected readonly submitting = signal(false);
  protected readonly successMessage = signal('');
  protected readonly errorMessage = signal('');

  protected readonly form = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
  });

  async submit(): Promise<void> {
    this.form.markAllAsTouched();
    if (this.form.invalid) return;

    this.submitting.set(true);
    this.errorMessage.set('');
    this.successMessage.set('');
    try {
      const res = await this.auth.forgotPassword(this.form.getRawValue().email);
      this.successMessage.set(res.message);
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.submitting.set(false);
    }
  }
}
