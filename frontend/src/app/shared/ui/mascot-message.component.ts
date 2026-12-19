import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { PreferencesStore } from '../../core/preferences/preferences.store';
import {
  COMPANION_META,
  CompanionCharacter,
  CompanionDisplayVariant,
  CompanionExpression,
  CompanionPose,
  resolveCompanionAsset,
} from './ui.types';

@Component({
  selector: 'sb-mascot-message',
  standalone: true,
  template: `
    @if (!(decorativeOnly() && prefs.hideCharacters())) {
      <div
        class="sb-mascot-wrap"
        [class.sb-mascot-sm]="size() === 'sm'"
        [class.sb-mascot-md]="size() === 'md'"
        [class.sb-mascot-lg]="size() === 'lg'"
        [class.sb-mascot-portrait]="variant() === 'portrait'"
      >
        @if (!prefs.hideCharacters()) {
          <div class="sb-avatar-frame" [style.background]="meta().accentBg">
            @if (!imageFailed()) {
              <img
                [src]="resolvedSrc()"
                [alt]="meta().name + ' (' + pose() + ' - ' + expression() + ')'"
                class="sb-avatar-img"
                (error)="onImageError()"
              />
            } @else {
              <div class="sb-avatar-fallback" [style.color]="meta().accentText" role="img" [attr.aria-label]="meta().name">
                <span class="sb-fallback-initial">{{ meta().initials }}</span>
                <span class="sb-fallback-pose">{{ pose() }}</span>
              </div>
            }
          </div>
        }

        @if (message() || title()) {
          <div class="sb-bubble">
            <div class="flex flex-wrap items-center gap-2 mb-1">
              <span class="sb-companion-pill" [style.background]="meta().accentBg" [style.color]="meta().accentText">
                {{ meta().name }}
              </span>
              <span class="sb-label">{{ title() || meta().role }}</span>
            </div>
            @if (message()) {
              <p class="m-0 text-sm leading-relaxed" style="color: var(--sb-text);">
                {{ message() }}
              </p>
            }
            <ng-content />
          </div>
        }
      </div>
    }
  `,
  styles: [`
    .sb-mascot-wrap {
      display: flex;
      align-items: center;
      gap: 0.9rem;
    }
    .sb-avatar-frame {
      flex-shrink: 0;
      border-radius: var(--sb-radius-md);
      border: 1px solid var(--sb-border);
      overflow: hidden;
      display: flex;
      align-items: center;
      justify-content: center;
      padding: 4px;
      box-shadow: var(--sb-shadow-sm);
    }
    .sb-mascot-sm .sb-avatar-frame { width: 52px; height: 52px; }
    .sb-mascot-md .sb-avatar-frame { width: 76px; height: 76px; }
    .sb-mascot-lg .sb-avatar-frame { width: 104px; height: 104px; }
    .sb-mascot-portrait.sb-mascot-md .sb-avatar-frame { width: 84px; height: 112px; }
    .sb-mascot-portrait.sb-mascot-lg .sb-avatar-frame { width: 112px; height: 152px; }
    .sb-avatar-img {
      width: 100%;
      height: 100%;
      object-fit: contain;
      display: block;
    }
    .sb-avatar-fallback {
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      text-align: center;
      padding: 0.25rem;
      width: 100%;
      height: 100%;
    }
    .sb-fallback-initial {
      font-family: var(--sb-font-display);
      font-weight: 700;
      font-size: 1.15rem;
      line-height: 1.1;
    }
    .sb-mascot-sm .sb-fallback-pose { display: none; }
    .sb-fallback-pose {
      font-size: 0.65rem;
      text-transform: capitalize;
      opacity: 0.85;
      margin-top: 0.1rem;
    }
    .sb-bubble {
      flex: 1;
      min-width: 0;
      background-color: var(--sb-surface);
      border: 1px solid var(--sb-border);
      border-radius: var(--sb-radius-md);
      padding: 0.85rem 1.05rem;
      box-shadow: var(--sb-shadow-sm);
    }
    .sb-companion-pill {
      display: inline-flex;
      align-items: center;
      padding: 0.12rem 0.55rem;
      border-radius: 9999px;
      font-size: 0.75rem;
      font-weight: 600;
    }
  `],
})
export class MascotMessageComponent {
  protected readonly prefs = inject(PreferencesStore);

  readonly character = input<CompanionCharacter>('pip');
  readonly pose = input<CompanionPose>('welcome');
  readonly expression = input<CompanionExpression>('happy');
  readonly size = input<'sm' | 'md' | 'lg'>('md');
  readonly variant = input<CompanionDisplayVariant>('avatar');
  readonly title = input<string>('');
  readonly message = input<string>('');
  readonly decorativeOnly = input<boolean>(false);
  readonly assetPath = input<string>('');

  protected readonly imageFailed = signal(false);

  readonly meta = computed(() => COMPANION_META[this.character()]);
  readonly resolvedSrc = computed(
    () =>
      this.assetPath() ||
      resolveCompanionAsset(this.character(), this.pose(), this.expression(), this.variant())
  );

  constructor() {
    effect(() => {
      this.resolvedSrc();
      this.imageFailed.set(false);
    });
  }

  protected onImageError(): void {
    this.imageFailed.set(true);
  }
}
