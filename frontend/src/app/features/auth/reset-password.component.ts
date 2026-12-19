import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthStore } from '../../core/auth/auth.store';
import { extractApiErrorMessage } from '../../core/http/api.interceptor';
import { PrimaryButtonComponent } from '../../shared/ui';
import { AuthShellComponent } from './auth-shell.component';

@Component({
  selector: 'app-reset-password',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, AuthShellComponent, PrimaryButtonComponent],
  template: `
    <app-auth-shell
      headline="Choose a fresh password."
      subtext="Pick a strong password with at least 8 characters to keep your study workspace secure."
    >
      <h2 class="sb-section-title m-0 mb-1">Reset password</h2>
      <p class="sb-label m-0 mb-6">Enter your new password below.</p>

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
          <label for="reset-token" class="block text-sm font-medium mb-1.5">Reset token</label>
          <input
            id="reset-token"
            type="text"
            formControlName="token"
            placeholder="Paste reset token"
            class="w-full px-3.5 py-2.5 rounded-xl border text-sm outline-none"
            style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text);"
          />
        </div>

        <div>
          <label for="reset-password" class="block text-sm font-medium mb-1.5">New password</label>
          <input
            id="reset-password"
            type="password"
            formControlName="newPassword"
            autocomplete="new-password"
            placeholder="At least 8 characters"
            class="w-full px-3.5 py-2.5 rounded-xl border text-sm outline-none"
            style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text);"
          />
          @if (form.controls.newPassword.touched && form.controls.newPassword.invalid) {
            <p class="text-xs mt-1 m-0" style="color: var(--sb-error-text);">Password must be at least 8 characters.</p>
          }
        </div>

        <sb-primary-button type="submit" [fullWidth]="true" [loading]="submitting()">
          Update Password
        </sb-primary-button>
      </form>

      <p class="text-sm text-center m-0 mt-6">
        <a routerLink="/login" class="font-medium no-underline" style="color: var(--sb-primary);">
          Return to sign in
        </a>
      </p>
    </app-auth-shell>
  `,
})
export class ResetPasswordComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthStore);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  protected readonly submitting = signal(false);
  protected readonly errorMessage = signal('');

  protected readonly form = this.fb.nonNullable.group({
    token: ['', [Validators.required]],
    newPassword: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(100)]],
  });

  ngOnInit(): void {
    const token = this.route.snapshot.queryParamMap.get('token');
    if (token) {
      this.form.patchValue({ token });
    }
  }

  async submit(): Promise<void> {
    this.form.markAllAsTouched();
    if (this.form.invalid) return;

    this.submitting.set(true);
    this.errorMessage.set('');
    try {
      const { token, newPassword } = this.form.getRawValue();
      await this.auth.resetPassword(token, newPassword);
      await this.router.navigateByUrl('/login');
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err, 'Reset link is invalid or expired.'));
    } finally {
      this.submitting.set(false);
    }
  }
}
