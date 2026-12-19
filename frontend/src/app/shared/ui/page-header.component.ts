import { Component, input } from '@angular/core';

@Component({
  selector: 'sb-page-header',
  standalone: true,
  template: `
    <header class="mb-7 flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
      <div class="min-w-0">
        @if (eyebrow()) {
          <p class="text-xs font-medium m-0 mb-1.5" style="color: var(--sb-primary);">
            {{ eyebrow() }}
          </p>
        }
        <h1 class="sb-page-title m-0">{{ title() }}</h1>
        @if (subtitle()) {
          <p class="mt-1.5 mb-0 text-sm leading-relaxed" style="color: var(--sb-muted);">
            {{ subtitle() }}
          </p>
        }
      </div>
      <div class="flex flex-wrap items-center gap-2.5 shrink-0">
        <ng-content select="[actions]" />
      </div>
    </header>
  `,
})
export class PageHeaderComponent {
  readonly title = input.required<string>();
  readonly subtitle = input('');
  readonly eyebrow = input('');
}
