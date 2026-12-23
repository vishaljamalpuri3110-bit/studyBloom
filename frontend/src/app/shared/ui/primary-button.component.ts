import { Component, computed, input, output } from '@angular/core';

@Component({
  selector: 'sb-primary-button',
  standalone: true,
  template: `
    <button
      [attr.type]="type()"
      [disabled]="disabled() || loading()"
      [class]="buttonClasses()"
      (click)="onClick($event)"
    >
      @if (loading()) {
        <span class="sb-spinner" aria-hidden="true"></span>
      }
      <span class="inline-flex items-center gap-2">
        <ng-content />
      </span>
    </button>
  `,
  styles: [`
    .sb-btn-primary {
      display: inline-flex;
      align-items: center;
      justify-content: center;
      gap: 0.5rem;
      background-color: var(--sb-primary);
      color: #FFFFFF;
      border: 1px solid var(--sb-primary);
      border-radius: var(--sb-radius-sm);
      font-family: var(--sb-font-sans);
      font-weight: 600;
      cursor: pointer;
      transition: background-color var(--sb-transition), transform var(--sb-transition), box-shadow var(--sb-transition);
      box-shadow: 0 2px 6px rgba(107, 86, 168, 0.22);
    }
    .sb-btn-primary:hover:not(:disabled) {
      background-color: var(--sb-primary-hover);
      border-color: var(--sb-primary-hover);
      box-shadow: 0 4px 12px rgba(107, 86, 168, 0.26);
      transform: translateY(-1px);
    }
    .sb-btn-primary:active:not(:disabled) {
      transform: translateY(0);
    }
    .sb-btn-primary:disabled {
      opacity: 0.58;
      cursor: not-allowed;
      box-shadow: none;
    }
    .sb-btn-sm { padding: 0.45rem 0.9rem; font-size: 0.8125rem; }
    .sb-btn-md { padding: 0.625rem 1.2rem; font-size: 0.9375rem; }
    .sb-btn-lg { padding: 0.78rem 1.5rem; font-size: 1rem; }
    .sb-spinner {
      width: 0.95rem;
      height: 0.95rem;
      border: 2px solid rgba(255, 255, 255, 0.35);
      border-top-color: #FFFFFF;
      border-radius: 9999px;
      animation: sb-spin 0.75s linear infinite;
    }
    @keyframes sb-spin {
      to { transform: rotate(360deg); }
    }
  `],
})
export class PrimaryButtonComponent {
  readonly type = input<'button' | 'submit' | 'reset'>('button');
  readonly disabled = input(false);
  readonly loading = input(false);
  readonly size = input<'sm' | 'md' | 'lg'>('md');
  readonly fullWidth = input(false);
  readonly clicked = output<MouseEvent>();

  readonly buttonClasses = computed(() => {
    const sizeCls = `sb-btn-${this.size()}`;
    const widthCls = this.fullWidth() ? 'w-full' : '';
    return `sb-btn-primary ${sizeCls} ${widthCls}`.trim();
  });

  onClick(event: MouseEvent): void {
    if (!this.disabled() && !this.loading()) {
      this.clicked.emit(event);
    }
  }
}
