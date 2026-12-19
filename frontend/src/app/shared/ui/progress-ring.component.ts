import { Component, computed, input } from '@angular/core';

@Component({
  selector: 'sb-progress-ring',
  standalone: true,
  template: `
    <div class="inline-flex flex-col items-center gap-1.5" role="img" [attr.aria-label]="ariaLabel()">
      <div class="relative inline-flex items-center justify-center" [style.width.px]="size()" [style.height.px]="size()">
        <svg [attr.width]="size()" [attr.height]="size()" [attr.viewBox]="'0 0 ' + size() + ' ' + size()">
          <circle
            class="sb-ring-track"
            [attr.cx]="center()"
            [attr.cy]="center()"
            [attr.r]="radius()"
            [attr.stroke-width]="strokeWidth()"
            fill="none"
          />
          <circle
            class="sb-ring-fill"
            [attr.cx]="center()"
            [attr.cy]="center()"
            [attr.r]="radius()"
            [attr.stroke-width]="strokeWidth()"
            [attr.stroke]="strokeColor()"
            [attr.stroke-dasharray]="circumference()"
            [attr.stroke-dashoffset]="dashOffset()"
            stroke-linecap="round"
            fill="none"
          />
        </svg>
        <span class="absolute text-sm font-semibold" style="color: var(--sb-text);">
          {{ clampedValue() }}%
        </span>
      </div>
      @if (label()) {
        <span class="sb-label text-center">{{ label() }}</span>
      }
    </div>
  `,
  styles: [`
    svg {
      transform: rotate(-90deg);
    }
    .sb-ring-track {
      stroke: var(--sb-lavender);
    }
    .sb-ring-fill {
      transition: stroke-dashoffset 400ms cubic-bezier(0.2, 0.8, 0.2, 1), stroke var(--sb-transition);
    }
  `],
})
export class ProgressRingComponent {
  readonly value = input.required<number>();
  readonly size = input(80);
  readonly strokeWidth = input(7);
  readonly label = input('');
  readonly tone = input<'auto' | 'primary' | 'mint' | 'coral'>('auto');

  readonly clampedValue = computed(() => Math.max(0, Math.min(100, Math.round(this.value()))));
  readonly center = computed(() => this.size() / 2);
  readonly radius = computed(() => Math.max(8, (this.size() - this.strokeWidth()) / 2));
  readonly circumference = computed(() => 2 * Math.PI * this.radius());
  readonly dashOffset = computed(
    () => this.circumference() * (1 - this.clampedValue() / 100)
  );

  readonly strokeColor = computed(() => {
    if (this.tone() === 'primary') return 'var(--sb-primary)';
    if (this.tone() === 'mint') return '#3C996C';
    if (this.tone() === 'coral') return 'var(--sb-coral)';
    const val = this.clampedValue();
    if (val >= 80) return '#3C996C';
    if (val >= 60) return '#D99326';
    return 'var(--sb-primary)';
  });

  readonly ariaLabel = computed(() => {
    const lbl = this.label() ? `${this.label()}: ` : '';
    return `${lbl}${this.clampedValue()} percent`;
  });
}
