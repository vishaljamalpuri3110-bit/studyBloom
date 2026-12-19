import { Component, input, output } from '@angular/core';
import { StudyCardComponent } from './study-card.component';
import { MascotMessageComponent } from './mascot-message.component';
import { PrimaryButtonComponent } from './primary-button.component';
import { CompanionCharacter, CompanionExpression, CompanionPose } from './ui.types';

@Component({
  selector: 'sb-empty-state',
  standalone: true,
  imports: [StudyCardComponent, MascotMessageComponent, PrimaryButtonComponent],
  template: `
    <sb-study-card padding="lg">
      <div class="flex flex-col items-center text-center max-w-md mx-auto py-4 gap-4">
        <sb-mascot-message
          [character]="character()"
          [pose]="pose()"
          [expression]="expression()"
          size="lg"
        />
        <div>
          <h3 class="sb-section-title m-0">{{ title() }}</h3>
          <p class="mt-2 mb-0 text-sm" style="color: var(--sb-muted);">
            {{ description() }}
          </p>
        </div>
        @if (actionLabel()) {
          <sb-primary-button (clicked)="action.emit()">
            {{ actionLabel() }}
          </sb-primary-button>
        }
      </div>
    </sb-study-card>
  `,
})
export class EmptyStateComponent {
  readonly title = input.required<string>();
  readonly description = input.required<string>();
  readonly character = input<CompanionCharacter>('pip');
  readonly pose = input<CompanionPose>('encouraging');
  readonly expression = input<CompanionExpression>('gentle');
  readonly actionLabel = input('');
  readonly action = output<void>();
}
