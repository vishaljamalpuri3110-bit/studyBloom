import { Component, input, output } from '@angular/core';
import { LucideAngularModule, Lock, Clock, CheckCircle2, ArrowRight } from 'lucide-angular';
import { StudyCardComponent } from './study-card.component';
import { MasteryBadgeComponent } from './mastery-badge.component';
import { SecondaryButtonComponent } from './secondary-button.component';

@Component({
  selector: 'sb-topic-card',
  standalone: true,
  imports: [
    LucideAngularModule,
    StudyCardComponent,
    MasteryBadgeComponent,
    SecondaryButtonComponent,
  ],
  template: `
    <sb-study-card
      [interactive]="!locked()"
      [accent]="locked() ? 'none' : completed() ? 'mint' : 'lavender'"
      padding="md"
    >
      <div class="flex flex-col gap-3">
        <div class="flex flex-wrap items-start justify-between gap-2">
          <div class="min-w-0 flex-1">
            @if (unitLabel()) {
              <p class="sb-label m-0">{{ unitLabel() }}</p>
            }
            <h3 class="sb-card-title mt-0.5 leading-snug break-words">{{ title() }}</h3>
          </div>
          <sb-mastery-badge [score]="masteryScore()" size="sm" />
        </div>

        <div class="flex flex-wrap items-center gap-3 text-xs" style="color: var(--sb-muted);">
          <span class="inline-flex items-center gap-1">
            <lucide-icon [img]="ClockIcon" class="w-3.5 h-3.5" aria-hidden="true" />
            {{ estimatedMinutes() }} min
          </span>
          @if (completed()) {
            <span class="inline-flex items-center gap-1 font-medium" style="color: var(--sb-success-text);">
              <lucide-icon [img]="CheckIcon" class="w-3.5 h-3.5" aria-hidden="true" />
              Lesson read
            </span>
          }
        </div>

        @if (locked()) {
          <div
            class="flex items-start gap-2 rounded-lg p-2.5 text-xs"
            style="background-color: var(--sb-background); border: 1px solid var(--sb-border); color: var(--sb-muted);"
          >
            <lucide-icon [img]="LockIcon" class="w-4 h-4 shrink-0 mt-0.5" aria-hidden="true" />
            <span>{{ lockReason() || 'Complete prerequisite topics first to unlock.' }}</span>
          </div>
        } @else {
          <div class="pt-1 flex justify-end">
            <sb-secondary-button size="sm" tone="lavender" (clicked)="selected.emit()">
              <span>{{ actionLabel() }}</span>
              <lucide-icon [img]="ArrowIcon" class="w-3.5 h-3.5" aria-hidden="true" />
            </sb-secondary-button>
          </div>
        }
      </div>
    </sb-study-card>
  `,
})
export class TopicCardComponent {
  readonly title = input.required<string>();
  readonly unitLabel = input('');
  readonly estimatedMinutes = input(25);
  readonly masteryScore = input(0);
  readonly locked = input(false);
  readonly lockReason = input('');
  readonly completed = input(false);
  readonly actionLabel = input('Study Topic');
  readonly selected = output<void>();

  protected readonly LockIcon = Lock;
  protected readonly ClockIcon = Clock;
  protected readonly CheckIcon = CheckCircle2;
  protected readonly ArrowIcon = ArrowRight;
}
