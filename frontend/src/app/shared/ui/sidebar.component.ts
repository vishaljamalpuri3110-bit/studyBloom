import { Component, computed, inject, input, output, signal } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import {
  LucideAngularModule,
  LayoutDashboard,
  BookOpen,
  FileUp,
  Layers,
  Sparkles,
  GraduationCap,
  FileSearch,
  Calendar,
  Flame,
  Mic,
  Swords,
  User,
  Settings,
  X,
  Flower2,
  PanelLeftClose,
  PanelLeftOpen,
} from 'lucide-angular';
import { FeatureFlagsService } from '../../core/features/feature-flags.service';
import { BRAND_LOGO_LIGHT, NavItem } from './ui.types';

export const DEFAULT_STUDY_NAV: NavItem[] = [
  { label: 'Dashboard', route: '/dashboard', icon: 'dashboard', section: 'dashboard' },
  { label: 'My Subjects', route: '/subjects', icon: 'subjects', section: 'learning' },
  { label: 'Syllabus & Notes', route: '/syllabus', icon: 'syllabus', section: 'learning' },
  { label: 'AI Tutor', route: '/ai-tutor', icon: 'tutor', section: 'learning' },
  { label: 'Flashcards', route: '/flashcards', icon: 'flashcards', section: 'learning' },
  { label: 'PYQ Analyzer', route: '/pyq-analyzer', icon: 'pyq', section: 'exam' },
  { label: 'AI Examiner', route: '/ai-examiner', icon: 'examiner', section: 'exam' },
  { label: 'Exam War-Room', route: '/war-room', icon: 'warroom', section: 'exam' },
  { label: 'Peer Battle', route: '/peer-battle', icon: 'battle', section: 'exam' },
  { label: 'Study Planner', route: '/study-planner', icon: 'planner', section: 'productivity' },
  { label: 'Profile', route: '/profile', icon: 'profile', section: 'account' },
  { label: 'Settings', route: '/settings', icon: 'settings', section: 'account' },
  { label: 'Viva Simulator', route: '/viva-simulator', icon: 'viva', section: 'experimental' },
];

@Component({
  selector: 'sb-sidebar',
  standalone: true,
  imports: [RouterLink, RouterLinkActive, LucideAngularModule],
  template: `
    @if (mobileOpen()) {
      <div
        class="fixed inset-0 z-40 lg:hidden backdrop-blur-[2px]"
        style="background-color: rgba(47, 42, 58, 0.28);"
        (click)="closeMobile.emit()"
      ></div>
    }

    <aside
      class="sb-sidebar"
      [class.sb-sidebar-open]="mobileOpen()"
      [class.sb-sidebar-collapsed]="collapsed()"
      aria-label="Primary study navigation"
    >
      <div class="flex items-center justify-between px-4 h-16 shrink-0 gap-2">
        <a
          routerLink="/"
          class="flex items-center gap-2.5 no-underline min-w-0"
          [title]="collapsed() ? 'StudyBloom Home' : ''"
          (click)="closeMobile.emit()"
        >
          @if (!logoFailed()) {
            <img
              [src]="logoSrc"
              alt="StudyBloom flower logo"
              class="w-8 h-8 rounded-full object-contain shrink-0"
              (error)="logoFailed.set(true)"
            />
          } @else {
            <span
              class="w-8 h-8 rounded-full flex items-center justify-center shrink-0"
              style="background-color: var(--sb-lavender); color: var(--sb-primary);"
            >
              <lucide-icon [img]="FlowerIcon" class="w-4 h-4" aria-hidden="true" />
            </span>
          }
          @if (!collapsed()) {
            <div class="min-w-0">
              <span class="block text-[0.95rem] font-semibold tracking-tight leading-tight truncate" style="color: var(--sb-text);">StudyBloom</span>
              <span class="block text-[11px] leading-tight mt-0.5 truncate" style="color: var(--sb-muted-subtle);">
                Study Workspace
              </span>
            </div>
          }
        </a>

        <!-- Desktop collapse / expand button -->
        <button
          type="button"
          class="hidden lg:inline-flex items-center justify-center h-8 w-8 rounded-lg border-0 bg-transparent cursor-pointer hover:bg-[var(--sb-background)] transition-colors shrink-0"
          style="color: var(--sb-muted-subtle);"
          [attr.aria-label]="collapsed() ? 'Expand sidebar' : 'Collapse sidebar'"
          [title]="collapsed() ? 'Expand sidebar' : 'Collapse sidebar'"
          (click)="flags.toggleSidebar()"
        >
          <lucide-icon [img]="collapsed() ? ExpandIcon : CollapseIcon" class="w-4 h-4" />
        </button>

        <!-- Mobile close drawer button -->
        <button
          type="button"
          class="lg:hidden p-1.5 rounded-lg border-0 bg-transparent cursor-pointer hover:bg-[var(--sb-background)]"
          style="color: var(--sb-muted);"
          aria-label="Close navigation menu"
          (click)="closeMobile.emit()"
        >
          <lucide-icon [img]="CloseIcon" class="w-5 h-5" />
        </button>
      </div>

      <nav class="flex-1 overflow-y-auto sb-slim-scroll px-3 py-2 pb-6 space-y-5">
        @for (group of visibleSections(); track group.key) {
          <div>
            @if (!collapsed()) {
              <p class="px-2.5 mb-1.5 text-[11px] font-medium tracking-[0.02em]" style="color: var(--sb-muted-subtle);">
                {{ group.label }}
              </p>
            } @else {
              <div class="mx-2 my-1.5 border-t" style="border-color: var(--sb-border);"></div>
            }
            <ul class="list-none m-0 p-0 space-y-0.5">
              @for (item of itemsFor(group.key); track item.route) {
                <li>
                  <a
                    [routerLink]="item.route"
                    routerLinkActive="sb-nav-active"
                    class="sb-nav-link"
                    [class.sb-nav-link-collapsed]="collapsed()"
                    [title]="collapsed() ? item.label : ''"
                    [attr.aria-label]="item.label"
                    (click)="onNavigate()"
                  >
                    <lucide-icon [img]="iconFor(item.icon)" class="w-[17px] h-[17px] shrink-0 opacity-85" aria-hidden="true" />
                    @if (!collapsed()) {
                      <span class="flex-1 truncate">{{ item.label }}</span>
                      @if (item.badge) {
                        <span
                          class="text-[10px] font-semibold px-1.5 py-0.5 rounded-full"
                          style="background-color: var(--sb-coral-soft); color: var(--sb-error-text);"
                        >
                          {{ item.badge }}
                        </span>
                      }
                    }
                  </a>
                </li>
              }
            </ul>
          </div>
        }
      </nav>
    </aside>
  `,
  styles: [`
    .sb-sidebar {
      position: fixed;
      top: 0;
      bottom: 0;
      left: 0;
      z-index: 45;
      width: 248px;
      background-color: var(--sb-surface);
      border-right: 1px solid var(--sb-border);
      display: flex;
      flex-direction: column;
      transform: translateX(-100%);
      transition: transform 220ms cubic-bezier(0.22, 1, 0.36, 1), width 220ms cubic-bezier(0.22, 1, 0.36, 1);
    }
    .sb-sidebar-open {
      transform: translateX(0);
    }
    @media (min-width: 1024px) {
      .sb-sidebar {
        position: sticky;
        top: 0;
        height: 100vh;
        transform: translateX(0);
        flex-shrink: 0;
      }
      .sb-sidebar-collapsed {
        width: 72px;
      }
    }
    .sb-nav-link {
      position: relative;
      display: flex;
      align-items: center;
      gap: 0.7rem;
      height: 36px;
      padding: 0 0.75rem;
      border-radius: 10px;
      color: var(--sb-muted);
      text-decoration: none;
      font-size: 0.855rem;
      font-weight: 500;
      transition: background-color var(--sb-transition), color var(--sb-transition);
    }
    .sb-nav-link-collapsed {
      justify-content: center;
      padding: 0;
    }
    .sb-nav-link:hover {
      background-color: var(--sb-background);
      color: var(--sb-text);
    }
    .sb-nav-active {
      background-color: var(--sb-lavender) !important;
      color: var(--sb-primary-hover) !important;
      font-weight: 600;
    }
    .sb-nav-active::before {
      content: '';
      position: absolute;
      left: 0;
      top: 8px;
      bottom: 8px;
      width: 3px;
      border-radius: 9999px;
      background-color: var(--sb-primary);
    }
    .sb-nav-link-collapsed.sb-nav-active::before {
      display: none;
    }
  `],
})
export class SidebarComponent {
  protected readonly flags = inject(FeatureFlagsService);

  readonly items = input<NavItem[]>(DEFAULT_STUDY_NAV);
  readonly mobileOpen = input(false);
  readonly closeMobile = output<void>();

  protected readonly collapsed = computed(() => !this.mobileOpen() && this.flags.sidebarCollapsed());

  protected readonly logoSrc = BRAND_LOGO_LIGHT;
  protected readonly logoFailed = signal(false);
  protected readonly CloseIcon = X;
  protected readonly FlowerIcon = Flower2;
  protected readonly CollapseIcon = PanelLeftClose;
  protected readonly ExpandIcon = PanelLeftOpen;

  private readonly allSections: Array<{ key: NavItem['section']; label: string }> = [
    { key: 'dashboard', label: 'Workspace' },
    { key: 'learning', label: 'Learning' },
    { key: 'exam', label: 'Exam Preparation' },
    { key: 'productivity', label: 'Productivity' },
    { key: 'account', label: 'Account' },
    { key: 'experimental', label: 'Optional Modules' },
  ];

  protected readonly visibleSections = computed(() =>
    this.allSections.filter((s) => {
      if (s.key === 'experimental' && !this.flags.experimentalEnabled()) return false;
      return this.itemsFor(s.key).length > 0;
    })
  );

  private readonly iconMap: Record<string, any> = {
    dashboard: LayoutDashboard,
    subjects: BookOpen,
    syllabus: FileUp,
    flashcards: Layers,
    tutor: Sparkles,
    examiner: GraduationCap,
    pyq: FileSearch,
    planner: Calendar,
    warroom: Flame,
    viva: Mic,
    battle: Swords,
    profile: User,
    settings: Settings,
  };

  protected itemsFor(section: NavItem['section']): NavItem[] {
    return this.items().filter((i) => i.section === section);
  }

  protected iconFor(key: string): any {
    return this.iconMap[key] ?? BookOpen;
  }

  protected onNavigate(): void {
    this.closeMobile.emit();
  }
}
