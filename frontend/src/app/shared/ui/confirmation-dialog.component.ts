import { Component, HostListener, input, output } from '@angular/core';
import { PrimaryButtonComponent } from './primary-button.component';
import { SecondaryButtonComponent } from './secondary-button.component';

@Component({
  selector: 'sb-confirmation-dialog',
  standalone: true,
  imports: [PrimaryButtonComponent, SecondaryButtonComponent],
  template: `
    @if (open()) {
      <div
        class="fixed inset-0 z-50 flex items-center justify-center p-4"
        style="background-color: rgba(57, 51, 68, 0.42);"
        role="dialog"
        aria-modal="true"
        [attr.aria-labelledby]="'sb-dialog-title'"
        (click)="onBackdropClick($event)"
      >
        <div
          class="w-full max-w-md rounded-2xl p-6"
          style="background-color: var(--sb-surface); border: 1px solid var(--sb-border); box-shadow: var(--sb-shadow-md);"
        >
          <h2 id="sb-dialog-title" class="sb-section-title m-0">{{ title() }}</h2>
          <p class="mt-2.5 mb-6 text-sm leading-relaxed" style="color: var(--sb-muted);">
            {{ message() }}
          </p>
          <div class="flex flex-wrap justify-end gap-2.5">
            <sb-secondary-button [disabled]="busy()" (clicked)="cancelled.emit()">
              {{ cancelLabel() }}
            </sb-secondary-button>
            @if (danger()) {
              <sb-secondary-button tone="danger" [disabled]="busy()" (clicked)="confirmed.emit()">
                {{ busy() ? 'Working...' : confirmLabel() }}
              </sb-secondary-button>
            } @else {
              <sb-primary-button [loading]="busy()" (clicked)="confirmed.emit()">
                {{ confirmLabel() }}
              </sb-primary-button>
            }
          </div>
        </div>
      </div>
    }
  `,
})
export class ConfirmationDialogComponent {
  readonly open = input(false);
  readonly title = input('Confirm action');
  readonly message = input('Are you sure you want to continue?');
  readonly confirmLabel = input('Confirm');
  readonly cancelLabel = input('Cancel');
  readonly danger = input(false);
  readonly busy = input(false);

  readonly confirmed = output<void>();
  readonly cancelled = output<void>();

  @HostListener('document:keydown.escape')
  onEscape(): void {
    if (this.open() && !this.busy()) {
      this.cancelled.emit();
    }
  }

  onBackdropClick(event: MouseEvent): void {
    if (event.target === event.currentTarget && !this.busy()) {
      this.cancelled.emit();
    }
  }
}
