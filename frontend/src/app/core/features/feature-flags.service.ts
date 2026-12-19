import { Injectable, effect, signal } from '@angular/core';

const SIDEBAR_STORAGE_KEY = 'sb_ui_sidebar_collapsed';
const EXPERIMENTAL_STORAGE_KEY = 'sb_ui_experimental_features';

@Injectable({ providedIn: 'root' })
export class FeatureFlagsService {
  readonly sidebarCollapsed = signal<boolean>(this.readFlag(SIDEBAR_STORAGE_KEY, false));
  readonly experimentalEnabled = signal<boolean>(this.readFlag(EXPERIMENTAL_STORAGE_KEY, false));

  constructor() {
    effect(() => {
      this.writeFlag(SIDEBAR_STORAGE_KEY, this.sidebarCollapsed());
    });
    effect(() => {
      this.writeFlag(EXPERIMENTAL_STORAGE_KEY, this.experimentalEnabled());
    });
  }

  toggleSidebar(): void {
    this.sidebarCollapsed.update((v) => !v);
  }

  setSidebarCollapsed(collapsed: boolean): void {
    this.sidebarCollapsed.set(collapsed);
  }

  setExperimentalEnabled(enabled: boolean): void {
    this.experimentalEnabled.set(enabled);
  }

  private readFlag(key: string, fallback: boolean): boolean {
    if (typeof localStorage === 'undefined') return fallback;
    try {
      const raw = localStorage.getItem(key);
      return raw === null ? fallback : raw === 'true';
    } catch {
      return fallback;
    }
  }

  private writeFlag(key: string, value: boolean): void {
    if (typeof localStorage === 'undefined') return;
    try {
      localStorage.setItem(key, String(value));
    } catch {
      // Ignore storage restrictions in private mode
    }
  }
}
