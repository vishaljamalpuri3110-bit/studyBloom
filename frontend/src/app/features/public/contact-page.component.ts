import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { AuthStore } from '../../core/auth/auth.store';
import { PrimaryButtonComponent, SecondaryButtonComponent } from '../../shared/ui';
import { PublicShellComponent } from './public-shell.component';

@Component({
  selector: 'sb-contact-page',
  standalone: true,
  imports: [
    CommonModule,
    RouterLink,
    PublicShellComponent,
    PrimaryButtonComponent,
    SecondaryButtonComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sb-public-shell>
      <section class="py-14 sm:py-20">
        <div class="mx-auto max-w-4xl px-5 sm:px-8 space-y-10 sb-animate-enter">
          <div class="space-y-3">
            <p class="text-xs font-semibold text-[var(--sb-primary)]">Contact &amp; Support</p>
            <h1 class="text-3xl sm:text-4xl font-semibold tracking-tight text-[var(--sb-text)]">
              Help, account questions, and student feedback.
            </h1>
            <p class="max-w-2xl text-base leading-relaxed text-[var(--sb-muted)]">
              Looking for setup help, troubleshooting an upload, or recovering access to your StudyBloom student account? Start with the self-service paths below.
            </p>
          </div>

          <div class="grid grid-cols-1 gap-5 md:grid-cols-2">
            <div class="rounded-2xl border border-[var(--sb-border)] bg-white p-6 space-y-3">
              <h2 class="text-base font-semibold text-[var(--sb-text)]">Account &amp; Password Help</h2>
              <p class="text-sm leading-relaxed text-[var(--sb-muted)]">
                Forgot your password or need to manage profile preferences, reduced-motion controls, or account deletion?
              </p>
              <div class="flex flex-wrap gap-2.5 pt-2">
                <sb-secondary-button size="sm" (clicked)="goTo('/forgot-password')">
                  Reset Password
                </sb-secondary-button>
                @if (auth.isAuthenticated()) {
                  <sb-primary-button size="sm" (clicked)="goTo('/settings')">
                    Open Settings
                  </sb-primary-button>
                }
              </div>
            </div>

            <div class="rounded-2xl border border-[var(--sb-border)] bg-white p-6 space-y-3">
              <h2 class="text-base font-semibold text-[var(--sb-text)]">Common Questions &amp; Setup</h2>
              <p class="text-sm leading-relaxed text-[var(--sb-muted)]">
                Check how syllabus parsing, pgvector document privacy, deterministic mastery scoring, and exam War-Room behave.
              </p>
              <div class="flex flex-wrap gap-2.5 pt-2">
                <a
                  routerLink="/"
                  fragment="faq"
                  class="inline-flex items-center justify-center rounded-xl border border-[var(--sb-border)] bg-white px-3.5 py-2 text-xs font-medium text-[var(--sb-text)] hover:bg-[var(--sb-lavender)]/40 transition-colors"
                >
                  Read FAQ
                </a>
                <sb-secondary-button size="sm" (clicked)="goTo('/features')">
                  View Features
                </sb-secondary-button>
              </div>
            </div>
          </div>

          <div class="rounded-2xl border border-[var(--sb-border)] bg-white/80 p-6 flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4">
            <div class="space-y-1">
              <p class="text-sm font-semibold text-[var(--sb-text)]">Project Feedback &amp; Bug Reports</p>
              <p class="text-xs leading-relaxed text-[var(--sb-muted)]">
                StudyBloom is maintained by the project engineering team. Please share bug reports or feature suggestions through the official repository issue tracker where this instance is hosted.
              </p>
            </div>
            <img
              src="assets/characters/expressions/pip-happy.png"
              alt="Pip the StudyBloom flower mascot"
              class="h-14 w-14 shrink-0 object-contain select-none"
            />
          </div>
        </div>
      </section>
    </sb-public-shell>
  `,
})
export class ContactPageComponent {
  protected readonly auth = inject(AuthStore);
  private readonly router = inject(Router);

  goTo(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
