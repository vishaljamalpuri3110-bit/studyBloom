import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { Router } from '@angular/router';
import { AuthStore } from '../../core/auth/auth.store';
import { PrimaryButtonComponent, ScrollRevealDirective } from '../../shared/ui';
import { PublicShellComponent } from './public-shell.component';

@Component({
  selector: 'sb-about-page',
  standalone: true,
  imports: [CommonModule, PublicShellComponent, PrimaryButtonComponent, ScrollRevealDirective],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sb-public-shell>
      <section class="py-14 sm:py-20">
        <div class="mx-auto max-w-5xl px-5 sm:px-8 space-y-12">
          <div class="grid grid-cols-1 items-center gap-8 md:grid-cols-12 sb-animate-enter">
            <div class="md:col-span-8 space-y-4">
              <p class="text-xs font-semibold text-[var(--sb-primary)]">About StudyBloom</p>
              <h1 class="text-3xl sm:text-4xl font-semibold tracking-tight text-[var(--sb-text)]">
                A quiet, honest learning companion built for real student workflows.
              </h1>
              <p class="text-base leading-relaxed text-[var(--sb-muted)]">
                Students rarely struggle because they lack another chat window. They struggle when syllabi, scattered lecture PDFs, past question papers, and revision deadlines live in disconnected places. StudyBloom connects them into one calm workspace.
              </p>
            </div>
            <div class="md:col-span-4 flex justify-start md:justify-end">
              <img
                src="assets/characters/expressions/pip-happy.png"
                alt="Pip the StudyBloom flower mascot"
                class="h-32 w-auto object-contain select-none"
              />
            </div>
          </div>

          <div class="grid grid-cols-1 gap-6 md:grid-cols-3" sbReveal>
            <div class="rounded-2xl border border-[var(--sb-border)] bg-white p-6 space-y-2.5">
              <h2 class="text-base font-semibold text-[var(--sb-text)]">Grounded over guesswork</h2>
              <p class="text-sm leading-relaxed text-[var(--sb-muted)]">
                Tutor responses cite exact filenames and page numbers from your own uploaded PDFs, and state clearly when a topic is missing from your notes.
              </p>
            </div>

            <div class="rounded-2xl border border-[var(--sb-border)] bg-white p-6 space-y-2.5">
              <h2 class="text-base font-semibold text-[var(--sb-text)]">Deterministic mastery</h2>
              <p class="text-sm leading-relaxed text-[var(--sb-muted)]">
                Topic scores, prerequisite readiness, adaptive difficulty, and SM-2 spaced repetition intervals are computed by transparent backend rules—not guessed by an LLM.
              </p>
            </div>

            <div class="rounded-2xl border border-[var(--sb-border)] bg-white p-6 space-y-2.5">
              <h2 class="text-base font-semibold text-[var(--sb-text)]">Designed for focus</h2>
              <p class="text-sm leading-relaxed text-[var(--sb-muted)]">
                Warm surfaces, readable typography, accessible contrast, and optional reduced-motion and hide-character controls keep studying calm even before deadlines.
              </p>
            </div>
          </div>

          <div class="rounded-3xl border border-[var(--sb-border)] bg-white p-8 flex flex-col sm:flex-row items-start sm:items-center justify-between gap-6" sbReveal>
            <div class="space-y-1.5">
              <h2 class="text-xl font-semibold text-[var(--sb-text)]">Ready to explore your study workspace?</h2>
              <p class="text-sm text-[var(--sb-muted)]">Sign in or create an account to upload your first syllabus.</p>
            </div>
            <sb-primary-button (clicked)="goTo(auth.isAuthenticated() ? '/dashboard' : '/register')">
              {{ auth.isAuthenticated() ? 'Go to Dashboard' : 'Get Started' }}
            </sb-primary-button>
          </div>
        </div>
      </section>
    </sb-public-shell>
  `,
})
export class AboutPageComponent {
  protected readonly auth = inject(AuthStore);
  private readonly router = inject(Router);

  goTo(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
