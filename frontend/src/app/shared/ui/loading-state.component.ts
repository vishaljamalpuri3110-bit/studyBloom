import { Component, input } from '@angular/core';
import { StudyCardComponent } from './study-card.component';

@Component({
  selector: 'sb-loading-state',
  standalone: true,
  imports: [StudyCardComponent],
  template: `
    @if (variant() === 'inline') {
      <div class="flex items-center gap-3 py-3" role="status" aria-live="polite">
        <span class="sb-dot-pulse" aria-hidden="true"></span>
        <span class="sb-label">{{ label() }}</span>
      </div>
    } @else {
      <sb-study-card padding="md">
        <div class="flex flex-col gap-3" role="status" aria-live="polite">
          <div class="sb-skeleton h-5 w-44 rounded-md"></div>
          <div class="sb-skeleton h-4 w-full rounded-md"></div>
          @if (!compact()) {
            <div class="sb-skeleton h-4 w-5/6 rounded-md"></div>
            <div class="grid grid-cols-1 sm:grid-cols-2 gap-3 pt-1">
              <div class="sb-skeleton h-20 rounded-xl"></div>
              <div class="sb-skeleton h-20 rounded-xl"></div>
            </div>
          }
          <span class="sr-only">{{ label() }}</span>
        </div>
      </sb-study-card>
    }
  `,
  styles: [`
    .sb-skeleton {
      background: linear-gradient(90deg, var(--sb-lavender) 25%, #F7F2FC 50%, var(--sb-lavender) 75%);
      background-size: 200% 100%;
      animation: sb-shimmer 1.4s ease-in-out infinite;
    }
    .sb-dot-pulse {
      width: 10px;
      height: 10px;
      border-radius: 9999px;
      background-color: var(--sb-primary);
      animation: sb-pulse 1s ease-in-out infinite;
    }
    @keyframes sb-shimmer {
      0% { background-position: 200% 0; }
      100% { background-position: -200% 0; }
    }
    @keyframes sb-pulse {
      0%, 100% { opacity: 0.45; transform: scale(0.9); }
      50% { opacity: 1; transform: scale(1.1); }
    }
  `],
})
export class LoadingStateComponent {
  readonly label = input('Preparing your study space...');
  readonly compact = input(false);
  readonly variant = input<'card' | 'inline'>('card');
}
