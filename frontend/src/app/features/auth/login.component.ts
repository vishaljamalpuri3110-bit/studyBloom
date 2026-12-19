import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthStore } from '../../core/auth/auth.store';
import { extractApiErrorMessage } from '../../core/http/api.interceptor';
import { PrimaryButtonComponent, SecondaryButtonComponent } from '../../shared/ui';
import { AuthShellComponent } from './auth-shell.component';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    RouterLink,
    AuthShellComponent,
    PrimaryButtonComponent,
    SecondaryButtonComponent,
  ],
  template: `
    <app-auth-shell>
      <h2 class="sb-section-title m-0 mb-1">Welcome back</h2>
      <p class="sb-label m-0 mb-6">Sign in to continue your study session.</p>

      @if (infoMessage()) {
        <div
          class="mb-4 rounded-xl border px-3.5 py-2.5 text-sm"
          style="background-color: var(--sb-success-bg); border-color: var(--sb-success-border); color: var(--sb-success-text);"
          role="status"
        >
          {{ infoMessage() }}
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
          <label for="login-email" class="block text-sm font-medium mb-1.5">Email</label>
          <input
            id="login-email"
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
          <div class="flex items-center justify-between mb-1.5">
            <label for="login-password" class="block text-sm font-medium">Password</label>
            <a routerLink="/forgot-password" class="text-xs font-medium no-underline" style="color: var(--sb-primary);">
              Forgot password?
            </a>
          </div>
          <input
            id="login-password"
            type="password"
            formControlName="password"
            autocomplete="current-password"
            placeholder="••••••••"
            class="w-full px-3.5 py-2.5 rounded-xl border text-sm outline-none"
            style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text);"
          />
          @if (form.controls.password.touched && form.controls.password.invalid) {
            <p class="text-xs mt-1 m-0" style="color: var(--sb-error-text);">Password is required.</p>
          }
        </div>

        <sb-primary-button type="submit" [fullWidth]="true" [loading]="submitting()">
          Sign In
        </sb-primary-button>
      </form>

      <div class="my-5 flex items-center gap-3">
        <div class="flex-1 h-px" style="background-color: var(--sb-border);"></div>
        <span class="sb-label text-xs">or</span>
        <div class="flex-1 h-px" style="background-color: var(--sb-border);"></div>
      </div>

      <sb-secondary-button [fullWidth]="true" tone="neutral" (clicked)="signInWithGoogle()">
        <span>Continue with Google</span>
      </sb-secondary-button>

      <p class="text-sm text-center m-0 mt-6" style="color: var(--sb-muted);">
        New to StudyBloom?
        <a routerLink="/register" class="font-semibold no-underline" style="color: var(--sb-primary);">
          Create a student account
        </a>
      </p>
    </app-auth-shell>
  `,
})
export class LoginComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthStore);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  protected readonly submitting = signal(false);
  protected readonly errorMessage = signal('');
  protected readonly infoMessage = signal('');

  protected readonly form = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required]],
  });

  async ngOnInit(): Promise<void> {
    const params = this.route.snapshot.queryParamMap;
    const oauthError = params.get('oauthError');
    if (oauthError) {
      this.errorMessage.set(oauthError);
    }
    const verifyToken = params.get('verifyToken');
    if (verifyToken) {
      try {
        const res = await this.auth.verifyEmail(verifyToken);
        this.infoMessage.set(res.message);
      } catch (err) {
        this.errorMessage.set(extractApiErrorMessage(err, 'Verification link is invalid or expired.'));
      }
    }
  }

  async submit(): Promise<void> {
    this.form.markAllAsTouched();
    if (this.form.invalid) return;

    this.submitting.set(true);
    this.errorMessage.set('');
    try {
      const { email, password } = this.form.getRawValue();
      const user = await this.auth.login(email, password);
      const redirect = this.route.snapshot.queryParamMap.get('redirect');
      const target = !user.onboardingCompleted
        ? '/onboarding'
        : redirect && redirect.startsWith('/')
          ? redirect
          : '/dashboard';
      await this.router.navigateByUrl(target);
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err, 'Invalid email or password.'));
    } finally {
      this.submitting.set(false);
    }
  }

  protected signInWithGoogle(): void {
    window.location.href = this.auth.googleLoginUrl();
  }
}
