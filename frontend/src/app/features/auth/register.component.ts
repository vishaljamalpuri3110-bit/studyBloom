import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthStore } from '../../core/auth/auth.store';
import { extractApiErrorMessage } from '../../core/http/api.interceptor';
import { PrimaryButtonComponent, SecondaryButtonComponent } from '../../shared/ui';
import { AuthShellComponent } from './auth-shell.component';

@Component({
  selector: 'app-register',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    RouterLink,
    AuthShellComponent,
    PrimaryButtonComponent,
    SecondaryButtonComponent,
  ],
  template: `
    <app-auth-shell
      headline="Start your personal learning garden."
      subtext="Create a student account to organize your syllabus, practice with spaced repetition, and track genuine mastery."
    >
      <h2 class="sb-section-title m-0 mb-1">Create student account</h2>
      <p class="sb-label m-0 mb-6">Takes less than a minute to set up.</p>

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
          <label for="reg-name" class="block text-sm font-medium mb-1.5">Full name</label>
          <input
            id="reg-name"
            type="text"
            formControlName="displayName"
            autocomplete="name"
            placeholder="Anni Sharma"
            class="w-full px-3.5 py-2.5 rounded-xl border text-sm outline-none"
            style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text);"
          />
          @if (form.controls.displayName.touched && form.controls.displayName.invalid) {
            <p class="text-xs mt-1 m-0" style="color: var(--sb-error-text);">Enter at least 2 characters.</p>
          }
        </div>

        <div>
          <label for="reg-email" class="block text-sm font-medium mb-1.5">Email</label>
          <input
            id="reg-email"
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

        <div>
          <label for="reg-password" class="block text-sm font-medium mb-1.5">Password</label>
          <input
            id="reg-password"
            type="password"
            formControlName="password"
            autocomplete="new-password"
            placeholder="At least 8 characters"
            class="w-full px-3.5 py-2.5 rounded-xl border text-sm outline-none"
            style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text);"
          />
          @if (form.controls.password.touched && form.controls.password.invalid) {
            <p class="text-xs mt-1 m-0" style="color: var(--sb-error-text);">Password must be at least 8 characters.</p>
          }
        </div>

        <sb-primary-button type="submit" [fullWidth]="true" [loading]="submitting()">
          Create Account
        </sb-primary-button>
      </form>

      <div class="my-5 flex items-center gap-3">
        <div class="flex-1 h-px" style="background-color: var(--sb-border);"></div>
        <span class="sb-label text-xs">or</span>
        <div class="flex-1 h-px" style="background-color: var(--sb-border);"></div>
      </div>

      <sb-secondary-button [fullWidth]="true" tone="neutral" (clicked)="signInWithGoogle()">
        <span>Sign up with Google</span>
      </sb-secondary-button>

      <p class="text-sm text-center m-0 mt-6" style="color: var(--sb-muted);">
        Already have an account?
        <a routerLink="/login" class="font-semibold no-underline" style="color: var(--sb-primary);">
          Sign in
        </a>
      </p>
    </app-auth-shell>
  `,
})
export class RegisterComponent {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthStore);
  private readonly router = inject(Router);

  protected readonly submitting = signal(false);
  protected readonly errorMessage = signal('');

  protected readonly form = this.fb.nonNullable.group({
    displayName: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(120)]],
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(100)]],
  });

  async submit(): Promise<void> {
    this.form.markAllAsTouched();
    if (this.form.invalid) return;

    this.submitting.set(true);
    this.errorMessage.set('');
    try {
      const { email, password, displayName } = this.form.getRawValue();
      await this.auth.register(email, password, displayName);
      await this.router.navigateByUrl('/onboarding');
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err, 'Unable to create your account.'));
    } finally {
      this.submitting.set(false);
    }
  }

  protected signInWithGoogle(): void {
    window.location.href = this.auth.googleLoginUrl();
  }
}
