import { Component, inject, input, signal } from '@angular/core';
import { LucideAngularModule, Flower2 } from 'lucide-angular';
import { PreferencesStore } from '../../core/preferences/preferences.store';
import { BRAND_LOGO_LIGHT, resolveCompanionAsset } from '../../shared/ui';

@Component({
  selector: 'app-auth-shell',
  standalone: true,
  imports: [LucideAngularModule],
  template: `
    <div
      class="min-h-screen flex flex-col lg:flex-row"
      style="background-color: var(--sb-background); color: var(--sb-text);"
    >
      <!-- Warm Editorial Brand Panel -->
      <div
        class="lg:w-5/12 xl:w-1/2 flex flex-col justify-between p-6 sm:p-10 lg:p-12 border-b lg:border-b-0 lg:border-r"
        style="background-color: var(--sb-surface); border-color: var(--sb-border);"
      >
        <div class="flex items-center gap-3">
          @if (!logoFailed()) {
            <img
              [src]="logoSrc"
              alt="StudyBloom flower logo"
              class="w-10 h-10 rounded-full object-contain shrink-0"
              (error)="logoFailed.set(true)"
            />
          } @else {
            <span
              class="w-10 h-10 rounded-full flex items-center justify-center shrink-0"
              style="background-color: var(--sb-lavender); color: var(--sb-primary);"
            >
              <lucide-icon [img]="FlowerIcon" class="w-5 h-5" aria-hidden="true" />
            </span>
          }
          <div>
            <span class="block text-base font-semibold leading-tight" style="color: var(--sb-text);">
              StudyBloom
            </span>
            <span class="block text-xs mt-0.5" style="color: var(--sb-muted);">
              Your little world of learning
            </span>
          </div>
        </div>

        <div class="my-8 lg:my-0 flex flex-col gap-6 max-w-md">
          <div>
            <h1 class="sb-page-title m-0 mb-3">{{ headline() }}</h1>
            <p class="text-sm sm:text-base m-0 leading-relaxed" style="color: var(--sb-muted);">
              {{ subtext() }}
            </p>
          </div>

          @if (!prefs.hideCharacters() && !anniFailed()) {
            <div class="flex items-end gap-4 pt-2">
              <img
                [src]="anniSrc"
                alt="Anni welcoming you to StudyBloom"
                class="h-44 sm:h-52 w-auto object-contain select-none block"
                (error)="anniFailed.set(true)"
              />
              <p class="text-xs leading-relaxed pb-3 m-0" style="color: var(--sb-muted);">
                Anni &amp; your study companions help turn your syllabus into a clear, stress-free exam plan.
              </p>
            </div>
          }
        </div>

        <p class="hidden lg:block text-xs m-0" style="color: var(--sb-muted-subtle);">
          Student-first privacy · Grounded syllabus citations · Deterministic mastery
        </p>
      </div>

      <!-- Form Panel -->
      <main class="flex-1 flex items-center justify-center p-5 sm:p-8 lg:p-12">
        <div
          class="w-full max-w-md rounded-2xl border p-6 sm:p-8"
          style="background-color: var(--sb-surface); border-color: var(--sb-border); box-shadow: var(--sb-shadow-sm);"
        >
          <ng-content />
        </div>
      </main>
    </div>
  `,
})
export class AuthShellComponent {
  protected readonly prefs = inject(PreferencesStore);

  readonly headline = input('Turn your syllabus into a calm, personal study plan.');
  readonly subtext = input(
    'Organize subjects, practice with spaced repetition, get grounded answers from your own notes, and track real exam readiness.'
  );

  protected readonly logoSrc = BRAND_LOGO_LIGHT;
  protected readonly anniSrc = resolveCompanionAsset('anni', 'welcome', 'happy', 'portrait');
  protected readonly logoFailed = signal(false);
  protected readonly anniFailed = signal(false);
  protected readonly FlowerIcon = Flower2;
}
