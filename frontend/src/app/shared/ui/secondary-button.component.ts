import { Component, computed, input, output } from '@angular/core';

@Component({
  selector: 'sb-secondary-button',
  standalone: true,
  template: `
    <button
      [attr.type]="type()"
      [disabled]="disabled() || loading()"
      [class]="buttonClasses()"
      (click)="onClick($event)"
    >
      <span class="inline-flex items-center gap-2">
        <ng-content />
      </span>
    </button>
  `,
  styles: [`
    .sb-btn-secondary {
      display: inline-flex;
      align-items: center;
      justify-content: center;
      gap: 0.5rem;
      border-radius: var(--sb-radius-sm);
      font-family: var(--sb-font-sans);
      font-weight: 600;
      cursor: pointer;
      transition: background-color var(--sb-transition), border-color var(--sb-transition), transform var(--sb-transition);
    }
    .sb-btn-secondary:hover:not(:disabled) {
      transform: translateY(-1px);
    }
    .sb-btn-secondary:disabled {
      opacity: 0.55;
      cursor: not-allowed;
    }
    .sb-tone-neutral {
      background-color: var(--sb-surface);
      color: var(--sb-text);
      border: 1px solid var(--sb-border);
    }
    .sb-tone-neutral:hover:not(:disabled) {
      background-color: var(--sb-surface-muted);
      border-color: var(--sb-border-strong);
      color: var(--sb-primary-hover);
    }
    .sb-tone-lavender {
      background-color: var(--sb-lavender);
      color: var(--sb-info-text);
      border: 1px solid var(--sb-info-border);
    }
    .sb-tone-lavender:hover:not(:disabled) {
      background-color: #E5DCF5;
    }
    .sb-tone-coral {
      background-color: var(--sb-coral-soft);
      color: var(--sb-error-text);
      border: 1px solid var(--sb-coral);
    }
    .sb-tone-danger {
      background-color: var(--sb-error-bg);
      color: var(--sb-error-text);
      border: 1px solid var(--sb-error-border);
    }
    .sb-btn-sm { padding: 0.45rem 0.9rem; font-size: 0.8125rem; }
    .sb-btn-md { padding: 0.625rem 1.2rem; font-size: 0.9375rem; }
    .sb-btn-lg { padding: 0.78rem 1.5rem; font-size: 1rem; }
  `],
})
export class SecondaryButtonComponent {
  readonly type = input<'button' | 'submit' | 'reset'>('button');
  readonly disabled = input(false);
  readonly loading = input(false);
  readonly size = input<'sm' | 'md' | 'lg'>('md');
  readonly tone = input<'neutral' | 'lavender' | 'coral' | 'danger'>('neutral');
  readonly fullWidth = input(false);
  readonly clicked = output<MouseEvent>();

  readonly buttonClasses = computed(() => {
    const sizeCls = `sb-btn-${this.size()}`;
    const toneCls = `sb-tone-${this.tone()}`;
    const widthCls = this.fullWidth() ? 'w-full' : '';
    return `sb-btn-secondary ${sizeCls} ${toneCls} ${widthCls}`.trim();
  });

  onClick(event: MouseEvent): void {
    if (!this.disabled() && !this.loading()) {
      this.clicked.emit(event);
    }
  }
}
