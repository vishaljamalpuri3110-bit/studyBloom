import { Component, computed, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { LucideAngularModule, Menu, Flame, Sparkles, LogOut } from 'lucide-angular';

@Component({
  selector: 'sb-top-navigation',
  standalone: true,
  imports: [RouterLink, LucideAngularModule],
  template: `
    <header
      class="sticky top-0 z-30 flex items-center justify-between gap-4 px-4 sm:px-6 lg:px-8 h-16 border-b"
      style="background-color: rgba(250, 248, 245, 0.88); backdrop-filter: blur(10px); border-color: var(--sb-border);"
    >
      <div class="flex items-center gap-3 min-w-0">
        <button
          type="button"
          class="lg:hidden p-2 rounded-lg border cursor-pointer"
          style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text);"
          aria-label="Open navigation menu"
          (click)="toggleSidebar.emit()"
        >
          <lucide-icon [img]="MenuIcon" class="w-5 h-5" />
        </button>

        <div class="flex items-center gap-2.5 min-w-0">
          <span class="text-sm font-semibold truncate" style="color: var(--sb-text);">
            {{ pageTitle() || 'Dashboard' }}
          </span>
          @if (examGoal()) {
            <span class="hidden sm:inline text-xs" style="color: var(--sb-border);">/</span>
            <span class="hidden sm:inline text-xs truncate" style="color: var(--sb-muted);">
              {{ examGoal() }}
            </span>
          }
        </div>
      </div>

      <div class="flex items-center gap-1.5 sm:gap-2.5 shrink-0">
        <div
          class="inline-flex items-center gap-1 px-2 sm:px-2.5 py-1 rounded-full text-xs font-medium border"
          style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text);"
          title="Current study streak"
        >
          <lucide-icon [img]="FlameIcon" class="w-3.5 h-3.5 shrink-0" style="color: var(--sb-coral);" aria-hidden="true" />
          <span>{{ streak() }}<span class="hidden sm:inline">d streak</span><span class="sm:hidden">d</span></span>
        </div>

        <div
          class="inline-flex items-center gap-1 px-2 sm:px-2.5 py-1 rounded-full text-xs font-medium border"
          style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text);"
          title="Total XP earned"
        >
          <lucide-icon [img]="SparklesIcon" class="w-3.5 h-3.5 shrink-0" style="color: var(--sb-primary);" aria-hidden="true" />
          <span>{{ xp() }}<span class="hidden sm:inline"> XP</span></span>
        </div>

        <a
          routerLink="/profile"
          class="inline-flex items-center gap-2 p-1 md:pr-3 rounded-full border no-underline transition-colors"
          style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text);"
          aria-label="Open student profile"
        >
          <span
            class="w-7 h-7 rounded-full flex items-center justify-center text-xs font-semibold"
            style="background-color: var(--sb-lavender); color: var(--sb-primary-hover);"
          >
            {{ initials() }}
          </span>
          <span class="hidden md:inline text-xs font-medium max-w-[120px] truncate">
            {{ displayName() || 'Student' }}
          </span>
        </a>

        @if (showLogout()) {
          <button
            type="button"
            class="p-2 rounded-full border cursor-pointer"
            style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-muted);"
            title="Sign out"
            aria-label="Sign out"
            (click)="logout.emit()"
          >
            <lucide-icon [img]="LogoutIcon" class="w-4 h-4" />
          </button>
        }
      </div>
    </header>
  `,
})
export class TopNavigationComponent {
  readonly pageTitle = input('Dashboard');
  readonly displayName = input('Student');
  readonly examGoal = input('');
  readonly xp = input(0);
  readonly streak = input(0);
  readonly showLogout = input(true);
  readonly toggleSidebar = output<void>();
  readonly logout = output<void>();

  protected readonly MenuIcon = Menu;
  protected readonly FlameIcon = Flame;
  protected readonly SparklesIcon = Sparkles;
  protected readonly LogoutIcon = LogOut;

  protected readonly initials = computed(() => {
    const name = (this.displayName() || 'S').trim();
    return name.charAt(0).toUpperCase();
  });
}
