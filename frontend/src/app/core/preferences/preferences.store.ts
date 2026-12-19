import { Injectable, computed, effect, signal } from '@angular/core';

export type NotificationTone = 'FRIENDLY' | 'QUIET' | 'PLAYFUL';

@Injectable({ providedIn: 'root' })
export class PreferencesStore {
  private readonly systemPrefersReducedMotion =
    typeof window !== 'undefined' &&
    typeof window.matchMedia === 'function' &&
    window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  readonly reducedMotion = signal<boolean>(this.systemPrefersReducedMotion);
  readonly hideCharacters = signal<boolean>(false);
  readonly notificationTone = signal<NotificationTone>('FRIENDLY');

  readonly effectiveReducedMotion = computed(
    () => this.reducedMotion() || this.systemPrefersReducedMotion
  );

  constructor() {
    effect(() => {
      if (typeof document !== 'undefined') {
        document.documentElement.setAttribute(
          'data-reduced-motion',
          String(this.effectiveReducedMotion())
        );
      }
    });
  }

  applyFromUser(prefs: {
    reducedMotion?: boolean;
    hideCharacters?: boolean;
    preferredTone?: string;
  }): void {
    if (typeof prefs.reducedMotion === 'boolean') {
      this.reducedMotion.set(prefs.reducedMotion);
    }
    if (typeof prefs.hideCharacters === 'boolean') {
      this.hideCharacters.set(prefs.hideCharacters);
    }
    if (
      prefs.preferredTone === 'FRIENDLY' ||
      prefs.preferredTone === 'QUIET' ||
      prefs.preferredTone === 'PLAYFUL'
    ) {
      this.notificationTone.set(prefs.preferredTone);
    }
  }
}
