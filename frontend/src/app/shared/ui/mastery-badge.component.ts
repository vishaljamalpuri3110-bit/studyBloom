import { Component, computed, input } from '@angular/core';

@Component({
  selector: 'sb-mastery-badge',
  standalone: true,
  template: `
    <span [class]="badgeClasses()" [attr.aria-label]="ariaText()">
      <span class="sb-dot" aria-hidden="true"></span>
      <span>{{ statusLabel() }}</span>
      @if (showScore()) {
        <span class="font-semibold">{{ roundedScore() }}%</span>
      }
    </span>
  `,
  styles: [`
    .sb-badge {
      display: inline-flex;
      align-items: center;
      gap: 0.4rem;
      border-radius: 9999px;
      font-weight: 600;
      border: 1px solid transparent;
      white-space: nowrap;
    }
    .sb-badge-sm { padding: 0.2rem 0.55rem; font-size: 0.75rem; }
    .sb-badge-md { padding: 0.28rem 0.72rem; font-size: 0.8125rem; }
    .sb-dot {
      width: 0.45rem;
      height: 0.45rem;
      border-radius: 9999px;
      background-color: currentColor;
    }
    .sb-band-red {
      background-color: var(--sb-error-bg);
      color: var(--sb-error-text);
      border-color: var(--sb-error-border);
    }
    .sb-band-amber {
      background-color: var(--sb-warning-bg);
      color: var(--sb-warning-text);
      border-color: var(--sb-warning-border);
    }
    .sb-band-green {
      background-color: var(--sb-success-bg);
      color: var(--sb-success-text);
      border-color: var(--sb-success-border);
    }
  `],
})
export class MasteryBadgeComponent {
  readonly score = input.required<number>();
  readonly showScore = input(true);
  readonly size = input<'sm' | 'md'>('md');

  readonly roundedScore = computed(() => Math.max(0, Math.min(100, Math.round(this.score()))));

  readonly band = computed<'red' | 'amber' | 'green'>(() => {
    const val = this.roundedScore();
    if (val >= 80) return 'green';
    if (val >= 60) return 'amber';
    return 'red';
  });

  readonly statusLabel = computed(() => {
    switch (this.band()) {
      case 'green':
        return 'Exam Ready';
      case 'amber':
        return 'Building';
      case 'red':
        return 'Needs Focus';
    }
  });

  readonly ariaText = computed(
    () => `Mastery ${this.roundedScore()} percent, ${this.statusLabel()}`
  );

  readonly badgeClasses = computed(
    () => `sb-badge sb-badge-${this.size()} sb-band-${this.band()}`
  );
}
