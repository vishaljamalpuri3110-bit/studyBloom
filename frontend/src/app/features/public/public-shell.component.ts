import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { Router, RouterLink, RouterLinkActive } from '@angular/router';
import { AuthStore } from '../../core/auth/auth.store';
import { BRAND_LOGO_LIGHT, PrimaryButtonComponent, SecondaryButtonComponent } from '../../shared/ui';

@Component({
  selector: 'sb-public-shell',
  standalone: true,
  imports: [
    CommonModule,
    RouterLink,
    RouterLinkActive,
    PrimaryButtonComponent,
    SecondaryButtonComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="public-root min-h-screen flex flex-col">
      <!-- Sticky minimalist top navbar -->
      <header class="public-header sticky top-0 z-40">
        <div class="mx-auto max-w-6xl px-5 sm:px-8 h-16 flex items-center justify-between gap-4">
          <a
            routerLink="/"
            class="flex items-center gap-2.5 text-[var(--sb-text)] focus-visible:outline-none"
            aria-label="StudyBloom Home"
          >
            <img
              [src]="logoUrl"
              alt="StudyBloom flower logo"
              class="h-9 w-9 rounded-full object-contain shrink-0"
            />
            <span class="text-[17px] font-semibold tracking-tight text-[var(--sb-text)]">
              StudyBloom
            </span>
          </a>

          <!-- Desktop links -->
          <nav aria-label="Public navigation" class="hidden md:flex items-center gap-1">
            <a
              routerLink="/features"
              routerLinkActive="nav-link-active"
              class="nav-link"
            >
              Features
            </a>
            <a
              routerLink="/"
              fragment="how-it-works"
              class="nav-link"
            >
              How It Works
            </a>
            <a
              routerLink="/about"
              routerLinkActive="nav-link-active"
              class="nav-link"
            >
              About
            </a>
            <a
              routerLink="/contact"
              routerLinkActive="nav-link-active"
              class="nav-link"
            >
              Contact
            </a>
          </nav>

          <!-- Auth CTAs + Mobile Menu Trigger -->
          <div class="flex items-center gap-2.5">
            @if (auth.isAuthenticated()) {
              <sb-primary-button size="sm" (clicked)="goTo('/dashboard')">
                Dashboard
              </sb-primary-button>
            } @else {
              <a
                routerLink="/login"
                class="hidden sm:inline-flex items-center justify-center rounded-xl px-3.5 py-2 text-sm font-medium text-[var(--sb-text)] hover:bg-[var(--sb-lavender)]/60 transition-colors"
              >
                Login
              </a>
              <sb-primary-button size="sm" (clicked)="goTo('/register')">
                Get Started
              </sb-primary-button>
            }

            <button
              type="button"
              class="md:hidden inline-flex h-9 w-9 items-center justify-center rounded-xl border border-[var(--sb-border)] bg-white text-[var(--sb-text)] hover:bg-[var(--sb-lavender)]/40 transition-colors"
              [attr.aria-expanded]="mobileMenuOpen()"
              aria-label="Toggle navigation menu"
              (click)="mobileMenuOpen.set(!mobileMenuOpen())"
            >
              @if (mobileMenuOpen()) {
                <svg class="h-4 w-4" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
                  <path d="M18 6 6 18M6 6l12 12" />
                </svg>
              } @else {
                <svg class="h-4 w-4" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
                  <path d="M4 7h16M4 12h16M4 17h16" />
                </svg>
              }
            </button>
          </div>
        </div>

        <!-- Mobile dropdown navigation -->
        @if (mobileMenuOpen()) {
          <div class="md:hidden border-t border-[var(--sb-border)] bg-[var(--sb-background)] px-5 py-4 sb-animate-enter">
            <nav aria-label="Mobile navigation" class="flex flex-col gap-1">
              <a
                routerLink="/features"
                routerLinkActive="nav-link-active"
                (click)="mobileMenuOpen.set(false)"
                class="nav-link"
              >
                Features
              </a>
              <a
                routerLink="/"
                fragment="how-it-works"
                (click)="mobileMenuOpen.set(false)"
                class="nav-link"
              >
                How It Works
              </a>
              <a
                routerLink="/about"
                routerLinkActive="nav-link-active"
                (click)="mobileMenuOpen.set(false)"
                class="nav-link"
              >
                About
              </a>
              <a
                routerLink="/contact"
                routerLinkActive="nav-link-active"
                (click)="mobileMenuOpen.set(false)"
                class="nav-link"
              >
                Contact
              </a>
            </nav>

            <div class="mt-4 pt-3 border-t border-[var(--sb-border)] flex flex-col gap-2">
              @if (auth.isAuthenticated()) {
                <sb-primary-button [fullWidth]="true" (clicked)="goTo('/dashboard')">
                  Go to Dashboard
                </sb-primary-button>
              } @else {
                <sb-secondary-button [fullWidth]="true" (clicked)="goTo('/login')">
                  Login
                </sb-secondary-button>
                <sb-primary-button [fullWidth]="true" (clicked)="goTo('/register')">
                  Get Started
                </sb-primary-button>
              }
            </div>
          </div>
        }
      </header>

      <!-- Main page flow -->
      <main class="flex-1 min-w-0">
        <ng-content />
      </main>

      <!-- Clean minimal footer -->
      <footer class="border-t border-[var(--sb-border)] bg-white/80">
        <div class="mx-auto max-w-6xl px-5 sm:px-8 py-14">
          <div class="grid grid-cols-1 gap-8 md:grid-cols-12">
            <div class="md:col-span-5 space-y-3">
              <a routerLink="/" class="inline-flex items-center gap-2.5 no-underline">
                <img
                  [src]="logoUrl"
                  alt="StudyBloom flower logo"
                  class="h-8 w-8 rounded-full object-contain"
                />
                <span class="text-base font-semibold tracking-tight text-[var(--sb-text)]">
                  StudyBloom
                </span>
              </a>
              <p class="max-w-xs text-sm leading-relaxed text-[var(--sb-muted)]">
                Your little world of learning. Turn syllabi and past papers into a calm, structured study path.
              </p>
            </div>

            <div class="md:col-span-2 space-y-2.5">
              <p class="text-xs font-semibold uppercase tracking-[0.04em] text-[var(--sb-muted-subtle)]">Product</p>
              <ul class="list-none p-0 m-0 space-y-2 text-sm text-[var(--sb-muted)]">
                <li><a routerLink="/features" class="footer-link">Features</a></li>
                <li><a routerLink="/" fragment="how-it-works" class="footer-link">How It Works</a></li>
                <li><a routerLink="/" fragment="companions" class="footer-link">Companions</a></li>
                <li><a routerLink="/" fragment="faq" class="footer-link">FAQ</a></li>
              </ul>
            </div>

            <div class="md:col-span-2 space-y-2.5">
              <p class="text-xs font-semibold uppercase tracking-[0.04em] text-[var(--sb-muted-subtle)]">Company</p>
              <ul class="list-none p-0 m-0 space-y-2 text-sm text-[var(--sb-muted)]">
                <li><a routerLink="/about" class="footer-link">About StudyBloom</a></li>
                <li><a routerLink="/contact" class="footer-link">Contact & Support</a></li>
              </ul>
            </div>

            <div class="md:col-span-3 space-y-2.5">
              <p class="text-xs font-semibold uppercase tracking-[0.04em] text-[var(--sb-muted-subtle)]">Student Portal</p>
              <ul class="list-none p-0 m-0 space-y-2 text-sm text-[var(--sb-muted)]">
                @if (auth.isAuthenticated()) {
                  <li><a routerLink="/dashboard" class="footer-link">Open Dashboard</a></li>
                  <li><a routerLink="/syllabus" class="footer-link">Syllabus &amp; Notes</a></li>
                  <li><a routerLink="/study-planner" class="footer-link">Study Planner</a></li>
                } @else {
                  <li><a routerLink="/login" class="footer-link">Student Login</a></li>
                  <li><a routerLink="/register" class="footer-link">Create Free Account</a></li>
                }
              </ul>
            </div>
          </div>

          <div class="mt-10 pt-6 border-t border-[var(--sb-border)] flex flex-col sm:flex-row items-start sm:items-center justify-between gap-3 text-xs text-[var(--sb-muted-subtle)]">
            <p class="m-0">StudyBloom — Personal AI Study Companion for Students.</p>
            <p class="m-0">Deterministic mastery tracking &amp; syllabus-grounded learning.</p>
          </div>
        </div>
      </footer>
    </div>
  `,
  styles: [
    `
      .public-root {
        background: var(--sb-background);
        color: var(--sb-text);
      }
      .public-header {
        background: rgba(250, 248, 245, 0.86);
        backdrop-filter: blur(14px);
        -webkit-backdrop-filter: blur(14px);
        border-bottom: 1px solid rgba(234, 228, 236, 0.85);
      }
      .nav-link {
        display: inline-flex;
        align-items: center;
        border-radius: 10px;
        padding: 0.45rem 0.85rem;
        font-size: 0.875rem;
        font-weight: 500;
        color: var(--sb-muted);
        text-decoration: none;
        transition: background-color 160ms ease, color 160ms ease;
      }
      .nav-link:hover {
        color: var(--sb-text);
        background: var(--sb-surface-muted);
      }
      .nav-link-active {
        color: var(--sb-primary-hover);
        background: var(--sb-lavender);
        font-weight: 600;
      }
      .footer-link {
        color: inherit;
        text-decoration: none;
        transition: color 150ms ease;
      }
      .footer-link:hover {
        color: var(--sb-primary);
      }
    `,
  ],
})
export class PublicShellComponent implements OnInit {
  protected readonly auth = inject(AuthStore);
  private readonly router = inject(Router);
  readonly logoUrl = BRAND_LOGO_LIGHT;
  readonly mobileMenuOpen = signal(false);

  ngOnInit(): void {
    void this.auth.ensureInitialized();
  }

  goTo(path: string): void {
    this.mobileMenuOpen.set(false);
    void this.router.navigateByUrl(path);
  }
}
