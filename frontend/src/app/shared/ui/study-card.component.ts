import { Component, computed, input } from '@angular/core';

@Component({
  selector: 'sb-study-card',
  standalone: true,
  template: `
    <section [class]="cardClasses()">
      @if (title() || subtitle()) {
        <header class="mb-4 flex items-start justify-between gap-3">
          <div class="min-w-0">
            @if (title()) {
              <h3 class="sb-card-title">{{ title() }}</h3>
            }
            @if (subtitle()) {
              <p class="sb-label mt-1 mb-0">{{ subtitle() }}</p>
            }
          </div>
          <ng-content select="[cardHeaderAction]" />
        </header>
      }
      <ng-content />
    </section>
  `,
  styles: [`
    .sb-card {
      background-color: var(--sb-surface);
      border: 1px solid var(--sb-border);
      border-radius: var(--sb-radius-md);
      box-shadow: var(--sb-shadow-sm);
      transition: box-shadow var(--sb-transition), border-color var(--sb-transition);
    }
    .sb-card-interactive:hover {
      box-shadow: var(--sb-shadow-md);
      border-color: #DCD2E6;
    }
    .sb-card-accent-lavender { border-top: 2px solid var(--sb-primary); }
    .sb-card-accent-coral { border-top: 2px solid var(--sb-coral); }
    .sb-card-accent-mint { border-top: 2px solid #63B98E; }
    .sb-pad-sm { padding: 1.125rem; }
    .sb-pad-md { padding: 1.5rem; }   /* 24px */
    .sb-pad-lg { padding: 1.75rem; }  /* 28px */
  `],
})
export class StudyCardComponent {
  readonly title = input<string>('');
  readonly subtitle = input<string>('');
  readonly accent = input<'none' | 'lavender' | 'coral' | 'mint'>('none');
  readonly padding = input<'sm' | 'md' | 'lg'>('md');
  readonly interactive = input(false);

  readonly cardClasses = computed(() => {
    const pad = `sb-pad-${this.padding()}`;
    const accent = this.accent() !== 'none' ? `sb-card-accent-${this.accent()}` : '';
    const hover = this.interactive() ? 'sb-card-interactive' : '';
    return `sb-card ${pad} ${accent} ${hover}`.trim();
  });
}
