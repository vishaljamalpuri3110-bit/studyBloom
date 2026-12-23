import { Component, input, output, signal } from '@angular/core';
import { DEFAULT_STUDY_NAV, SidebarComponent } from './sidebar.component';
import { TopNavigationComponent } from './top-navigation.component';
import { NavItem } from './ui.types';

@Component({
  selector: 'sb-app-shell',
  standalone: true,
  imports: [SidebarComponent, TopNavigationComponent],
  template: `
    <a
      href="#sb-main-content"
      class="sr-only focus:not-sr-only focus:fixed focus:top-2 focus:left-2 focus:z-50 focus:px-3 focus:py-2 focus:rounded-lg"
      style="background-color: var(--sb-primary); color: #FFFFFF;"
    >
      Skip to main content
    </a>

    <div class="min-h-screen flex" style="background-color: var(--sb-background); color: var(--sb-text);">
      <sb-sidebar
        [items]="navItems()"
        [mobileOpen]="mobileNavOpen()"
        (closeMobile)="mobileNavOpen.set(false)"
      />

      <div class="flex-1 min-w-0 flex flex-col">
        <sb-top-navigation
          [pageTitle]="pageTitle()"
          [displayName]="displayName()"
          [examGoal]="examGoal()"
          [xp]="xp()"
          [streak]="streak()"
          (toggleSidebar)="mobileNavOpen.set(!mobileNavOpen())"
          (logout)="logoutRequested.emit()"
        />

        <main id="sb-main-content" class="flex-1 min-w-0 w-full max-w-7xl mx-auto px-4 sm:px-6 lg:px-10 py-6 sm:py-8 sb-animate-enter">
          <ng-content />
        </main>
      </div>
    </div>
  `,
})
export class AppShellComponent {
  readonly navItems = input<NavItem[]>(DEFAULT_STUDY_NAV);
  readonly pageTitle = input('Dashboard');
  readonly displayName = input('Student');
  readonly examGoal = input('');
  readonly xp = input(0);
  readonly streak = input(0);
  readonly logoutRequested = output<void>();

  protected readonly mobileNavOpen = signal(false);
}
