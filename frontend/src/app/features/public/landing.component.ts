import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import {
  LucideAngularModule,
  Sparkles,
  BookOpen,
  Layers,
  FileSearch,
  TrendingUp,
  Calendar,
  Flame,
  Swords,
  ArrowRight,
  ChevronDown,
  FileText,
  CheckCircle2,
  ShieldCheck,
} from 'lucide-angular';
import { AuthStore } from '../../core/auth/auth.store';
import { PreferencesStore } from '../../core/preferences/preferences.store';
import { PrimaryButtonComponent, ScrollRevealDirective, SecondaryButtonComponent } from '../../shared/ui';
import { PublicShellComponent } from './public-shell.component';

interface CharacterIntro {
  id: string;
  name: string;
  role: string;
  personality: string;
  focus: string;
  image: string;
  alt: string;
  surface: string;
  badgeColor: string;
}

interface FeatureHighlight {
  title: string;
  description: string;
  tag: string;
  accent: string;
  iconColor: string;
  icon: typeof Sparkles;
}

interface JourneyStep {
  step: string;
  title: string;
  description: string;
}

interface FaqItem {
  question: string;
  answer: string;
}

@Component({
  selector: 'sb-landing',
  standalone: true,
  imports: [
    CommonModule,
    RouterLink,
    LucideAngularModule,
    PublicShellComponent,
    PrimaryButtonComponent,
    SecondaryButtonComponent,
    ScrollRevealDirective,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sb-public-shell>
      <!-- 1. HERO SECTION -->
      <section class="hero-backdrop relative overflow-x-clip pt-12 pb-16 sm:pt-20 sm:pb-24">
        <div class="mx-auto max-w-6xl px-5 sm:px-8 relative z-10">
          <div class="grid grid-cols-1 items-center gap-12 lg:grid-cols-12">
            <!-- Editorial Copy -->
            <div class="lg:col-span-6 space-y-6 sb-animate-enter">
              <div
                class="inline-flex items-center gap-2 rounded-full border px-3.5 py-1.5 text-xs font-medium shadow-[var(--sb-shadow-sm)]"
                style="background-color: rgba(255,255,255,0.9); border-color: var(--sb-border); color: var(--sb-primary);"
              >
                <span class="h-2 w-2 rounded-full" style="background-color: var(--sb-sage);"></span>
                <span>Your calm, visual-first study workspace</span>
              </div>

              <h1 class="hero-headline text-[var(--sb-text)]">
                Turn any syllabus into a calm, personal path to exam readiness.
              </h1>

              <p class="max-w-xl text-base sm:text-[1.0625rem] leading-relaxed text-[var(--sb-muted)]">
                Upload your syllabus, notes, and past papers. StudyBloom maps units and prerequisites, teaches from your own pages with exact citations, and tracks your real mastery so you always know what to study next.
              </p>

              <div class="flex flex-wrap items-center gap-3 pt-1">
                @if (auth.isAuthenticated()) {
                  <sb-primary-button size="lg" (clicked)="goTo('/dashboard')">
                    <span>Open Dashboard</span>
                    <lucide-icon [img]="ArrowRightIcon" class="w-4 h-4" aria-hidden="true" />
                  </sb-primary-button>
                } @else {
                  <sb-primary-button size="lg" (clicked)="goTo('/register')">
                    <span>Get Started</span>
                    <lucide-icon [img]="ArrowRightIcon" class="w-4 h-4" aria-hidden="true" />
                  </sb-primary-button>
                  <sb-secondary-button size="lg" tone="neutral" (clicked)="goTo('/login')">
                    Login
                  </sb-secondary-button>
                }
                <a
                  href="#how-it-works"
                  class="inline-flex items-center gap-1.5 px-3 py-2 text-sm font-medium no-underline hover:underline"
                  style="color: var(--sb-primary);"
                >
                  <span>See how it works</span>
                  <lucide-icon [img]="ChevronDownIcon" class="w-4 h-4" aria-hidden="true" />
                </a>
              </div>

              <div class="pt-3 flex flex-wrap items-center gap-x-5 gap-y-2.5 text-xs font-medium text-[var(--sb-muted)]">
                <span class="inline-flex items-center gap-1.5">
                  <lucide-icon [img]="CheckCircleIcon" class="w-3.5 h-3.5 shrink-0" style="color: var(--sb-sage);" aria-hidden="true" />
                  Page-cited AI Tutor
                </span>
                <span class="inline-flex items-center gap-1.5">
                  <lucide-icon [img]="ShieldCheckIcon" class="w-3.5 h-3.5 shrink-0" style="color: var(--sb-primary);" aria-hidden="true" />
                  Private per-student notes
                </span>
                <span class="inline-flex items-center gap-1.5">
                  <lucide-icon [img]="FlameIcon" class="w-3.5 h-3.5 shrink-0" style="color: var(--sb-coral);" aria-hidden="true" />
                  Spaced review &amp; War-Room
                </span>
              </div>
            </div>

            <!-- Elevated Workspace Preview Stage -->
            <div class="lg:col-span-6 sb-hero-enter">
              <div class="hero-stage relative rounded-[26px] border p-5 sm:p-7 shadow-[var(--sb-shadow-md)]">
                <!-- Soft ambient orbs -->
                <div class="pointer-events-none absolute -top-8 -right-8 h-36 w-36 rounded-full blur-3xl opacity-60" style="background-color: var(--sb-lavender);"></div>
                <div class="pointer-events-none absolute -bottom-8 -left-8 h-32 w-32 rounded-full blur-3xl opacity-70" style="background-color: var(--sb-sage-soft);"></div>

                <!-- Mini workspace header bar -->
                <div class="relative flex items-center justify-between pb-4 mb-4 border-b" style="border-color: var(--sb-border);">
                  <div class="flex items-center gap-2">
                    <span class="w-2.5 h-2.5 rounded-full" style="background-color: #EFA898;"></span>
                    <span class="w-2.5 h-2.5 rounded-full" style="background-color: #EDD08B;"></span>
                    <span class="w-2.5 h-2.5 rounded-full" style="background-color: #A4D8BC;"></span>
                    <span class="ml-2 text-xs font-medium" style="color: var(--sb-muted);">StudyBloom Workspace</span>
                  </div>
                  <span
                    class="rounded-full px-2.5 py-0.5 text-[11px] font-semibold"
                    style="background-color: var(--sb-sage-soft); color: var(--sb-sage);"
                  >
                    Visual-First
                  </span>
                </div>

                <!-- Companion & highlights row -->
                <div class="relative grid grid-cols-1 sm:grid-cols-12 gap-4 items-center">
                  <div class="sm:col-span-6 flex items-end justify-center gap-2 rounded-2xl p-3 pt-4" style="background: linear-gradient(180deg, #F7F4FC 0%, #EFEAF8 100%);">
                    @if (!prefs.hideCharacters()) {
                      <img
                        src="assets/characters/welcome/welcome-waving.png"
                        alt="Anni welcoming students with a notebook"
                        class="h-44 sm:h-48 w-auto object-contain sb-float-soft select-none"
                      />
                      <img
                        src="assets/characters/expressions/pip-happy.png"
                        alt="Pip the StudyBloom flower mascot"
                        class="h-16 sm:h-20 w-auto object-contain sb-float-soft-delayed mb-2 select-none"
                      />
                    } @else {
                      <div class="py-10 text-center space-y-2">
                        <img
                          src="assets/brand/studybloom-logo/pip-logo-light.png"
                          alt="StudyBloom logo"
                          class="mx-auto h-14 w-14 object-contain"
                        />
                        <p class="text-xs font-semibold m-0" style="color: var(--sb-text);">Focused Study Mode</p>
                      </div>
                    }
                  </div>

                  <div class="sm:col-span-6 space-y-2.5">
                    <div class="rounded-xl border bg-white p-3 shadow-[var(--sb-shadow-sm)]" style="border-color: var(--sb-border);">
                      <div class="flex items-center gap-2 mb-1">
                        <lucide-icon [img]="FileTextIcon" class="w-3.5 h-3.5" style="color: var(--sb-primary);" aria-hidden="true" />
                        <span class="text-xs font-semibold" style="color: var(--sb-text);">Syllabus Mapped</span>
                      </div>
                      <p class="text-[11px] m-0 leading-snug" style="color: var(--sb-muted);">Units, topics &amp; prerequisites extracted from your PDF.</p>
                    </div>

                    <div class="rounded-xl border bg-white p-3 shadow-[var(--sb-shadow-sm)]" style="border-color: var(--sb-border);">
                      <div class="flex items-center gap-2 mb-1">
                        <lucide-icon [img]="SparklesIcon" class="w-3.5 h-3.5" style="color: var(--sb-sage);" aria-hidden="true" />
                        <span class="text-xs font-semibold" style="color: var(--sb-text);">Cited Diagrams</span>
                      </div>
                      <p class="text-[11px] m-0 leading-snug" style="color: var(--sb-muted);">Step-by-step explanations with flowcharts &amp; page refs.</p>
                    </div>

                    <div class="rounded-xl border bg-white p-3 shadow-[var(--sb-shadow-sm)]" style="border-color: var(--sb-border);">
                      <div class="flex items-center gap-2 mb-1">
                        <lucide-icon [img]="LayersIcon" class="w-3.5 h-3.5" style="color: var(--sb-coral);" aria-hidden="true" />
                        <span class="text-xs font-semibold" style="color: var(--sb-text);">Active Recall</span>
                      </div>
                      <p class="text-[11px] m-0 leading-snug" style="color: var(--sb-muted);">Type-and-verify flashcards scheduled by SM-2.</p>
                    </div>
                  </div>
                </div>

                <!-- Structured 3-step strip -->
                <div class="relative mt-5 grid grid-cols-3 gap-2.5 border-t pt-4 text-center" style="border-color: var(--sb-border);">
                  <div class="rounded-xl px-2.5 py-2.5" style="background-color: var(--sb-background);">
                    <p class="text-xs font-semibold m-0 text-[var(--sb-text)]">1. Upload</p>
                    <p class="text-[11px] m-0 mt-0.5 text-[var(--sb-muted)]">Syllabus &amp; PYQs</p>
                  </div>
                  <div class="rounded-xl px-2.5 py-2.5" style="background-color: var(--sb-lavender);">
                    <p class="text-xs font-semibold m-0 text-[var(--sb-text)]">2. Learn</p>
                    <p class="text-[11px] m-0 mt-0.5 text-[var(--sb-muted)]">Cited notes &amp; visuals</p>
                  </div>
                  <div class="rounded-xl px-2.5 py-2.5" style="background-color: var(--sb-sage-soft);">
                    <p class="text-xs font-semibold m-0 text-[var(--sb-text)]">3. Master</p>
                    <p class="text-[11px] m-0 mt-0.5 text-[var(--sb-muted)]">0–100% readiness</p>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </section>

      <!-- 2. CORE CAPABILITIES GRID (Icon-Led Modern Cards) -->
      <section class="border-t border-[var(--sb-border)] bg-white/70 py-16 sm:py-24" sbReveal>
        <div class="mx-auto max-w-6xl px-5 sm:px-8">
          <div class="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
            <div class="max-w-2xl space-y-2">
              <p class="text-xs font-semibold uppercase tracking-[0.04em]" style="color: var(--sb-primary);">Core Capabilities</p>
              <h2 class="section-headline text-[var(--sb-text)]">
                Every study tool connected into one coherent workspace.
              </h2>
            </div>
            <a
              routerLink="/features"
              class="inline-flex items-center gap-1.5 text-sm font-medium no-underline hover:underline shrink-0"
              style="color: var(--sb-primary);"
            >
              <span>Explore all features</span>
              <lucide-icon [img]="ArrowRightIcon" class="w-4 h-4" aria-hidden="true" />
            </a>
          </div>

          <div class="mt-10 grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
            @for (feat of features; track feat.title) {
              <div class="sb-card-interactive rounded-2xl border bg-white p-5 flex flex-col gap-3 shadow-[var(--sb-shadow-sm)]" style="border-color: var(--sb-border);">
                <div class="flex items-center justify-between gap-2">
                  <span
                    class="w-10 h-10 rounded-xl flex items-center justify-center shrink-0"
                    [style.background]="feat.accent"
                    [style.color]="feat.iconColor"
                  >
                    <lucide-icon [img]="feat.icon" class="w-4 h-4" aria-hidden="true" />
                  </span>
                  <span
                    class="rounded-full px-2.5 py-0.5 text-[11px] font-medium"
                    style="background-color: var(--sb-background); color: var(--sb-muted);"
                  >
                    {{ feat.tag }}
                  </span>
                </div>
                <div class="space-y-1.5">
                  <h3 class="text-[0.98rem] font-semibold text-[var(--sb-text)] m-0">
                    {{ feat.title }}
                  </h3>
                  <p class="text-[0.84rem] leading-relaxed text-[var(--sb-muted)] m-0">
                    {{ feat.description }}
                  </p>
                </div>
              </div>
            }
          </div>
        </div>
      </section>

      <!-- 3. HOW IT WORKS -->
      <section id="how-it-works" class="border-t border-[var(--sb-border)] py-16 sm:py-24" sbReveal>
        <div class="mx-auto max-w-6xl px-5 sm:px-8">
          <div class="max-w-2xl space-y-2">
            <p class="text-xs font-semibold uppercase tracking-[0.04em]" style="color: var(--sb-primary);">How It Works</p>
            <h2 class="section-headline text-[var(--sb-text)]">
              From scattered PDFs to calm exam confidence in four steps.
            </h2>
          </div>

          <div class="mt-10 grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-4 relative">
            <div class="hidden lg:block absolute top-11 left-12 right-12 h-px" style="background-color: var(--sb-border-strong);" aria-hidden="true"></div>
            @for (item of workflow; track item.step) {
              <div class="relative rounded-2xl border bg-white p-6 space-y-3 shadow-[var(--sb-shadow-sm)] sb-card-interactive" style="border-color: var(--sb-border);">
                <div
                  class="relative z-10 inline-flex h-9 w-9 items-center justify-center rounded-xl text-xs font-semibold"
                  style="background-color: var(--sb-lavender); color: var(--sb-primary-hover);"
                >
                  {{ item.step }}
                </div>
                <h3 class="text-base font-semibold text-[var(--sb-text)] m-0">
                  {{ item.title }}
                </h3>
                <p class="text-sm leading-relaxed text-[var(--sb-muted)] m-0">
                  {{ item.description }}
                </p>
              </div>
            }
          </div>
        </div>
      </section>

      <!-- 4. PERSONALIZED LEARNING & DETERMINISTIC MASTERY -->
      <section class="border-t border-[var(--sb-border)] bg-white/70 py-16 sm:py-24" sbReveal>
        <div class="mx-auto max-w-6xl px-5 sm:px-8">
          <div class="grid grid-cols-1 items-center gap-10 lg:grid-cols-12">
            <div class="lg:col-span-6 space-y-5">
              <p class="text-xs font-semibold uppercase tracking-[0.04em]" style="color: var(--sb-primary);">Personalized Mastery</p>
              <h2 class="section-headline text-[var(--sb-text)]">
                Spot weak prerequisites early—never guess how ready you are.
              </h2>
              <p class="text-sm sm:text-base leading-relaxed text-[var(--sb-muted)]">
                Unlike chatbots that guess progress, StudyBloom calculates every topic's 0–100% score deterministically from quiz accuracy, examiner rubrics, recency, and repeated mistakes.
              </p>

              <ul class="list-none p-0 m-0 space-y-3.5 text-sm text-[var(--sb-text)]">
                <li class="flex items-start gap-3">
                  <span class="mt-1.5 h-2.5 w-2.5 rounded-full shrink-0" style="background-color: var(--sb-error-border);"></span>
                  <span><strong>Below 60% (Needs Focus):</strong> Flagged for prerequisite review and prioritized in your daily plan and Exam War-Room.</span>
                </li>
                <li class="flex items-start gap-3">
                  <span class="mt-1.5 h-2.5 w-2.5 rounded-full shrink-0" style="background-color: var(--sb-warning-border);"></span>
                  <span><strong>60–79% (Building):</strong> Scheduled for SM-2 spaced repetition and adaptive drills until concepts hold steady.</span>
                </li>
                <li class="flex items-start gap-3">
                  <span class="mt-1.5 h-2.5 w-2.5 rounded-full shrink-0" style="background-color: var(--sb-success-border);"></span>
                  <span><strong>80%+ (Exam Ready):</strong> Unlocks dependent topics in your Knowledge Graph and keeps light retention intervals.</span>
                </li>
              </ul>
            </div>

            <div class="lg:col-span-6">
              <div class="sb-surface-wash p-6 sm:p-8 space-y-5">
                <div class="flex items-center justify-between border-b pb-4" style="border-color: var(--sb-border);">
                  <div>
                    <p class="text-sm font-semibold m-0 text-[var(--sb-text)]">How Mastery Bands Work</p>
                    <p class="text-xs m-0 mt-0.5 text-[var(--sb-muted)]">Calculated from your real quizzes, flashcards &amp; evaluations</p>
                  </div>
                  @if (!prefs.hideCharacters()) {
                    <img
                      src="assets/characters/learning/learning-calm.png"
                      alt="Manii learning guide"
                      class="h-12 w-12 rounded-full object-contain p-1"
                      style="background-color: var(--sb-sage-soft);"
                    />
                  }
                </div>

                <div class="space-y-4">
                  <div class="space-y-1.5">
                    <div class="flex items-center justify-between text-xs font-medium">
                      <span class="text-[var(--sb-text)]">Needs Focus · Prerequisite Check</span>
                      <span style="color: var(--sb-error-text);">0–59%</span>
                    </div>
                    <div class="h-2.5 w-full rounded-full overflow-hidden" style="background-color: var(--sb-background);">
                      <div class="h-full rounded-full" style="width: 42%; background-color: var(--sb-coral);"></div>
                    </div>
                  </div>

                  <div class="space-y-1.5">
                    <div class="flex items-center justify-between text-xs font-medium">
                      <span class="text-[var(--sb-text)]">Building · Active Spaced Review</span>
                      <span style="color: var(--sb-warning-text);">60–79%</span>
                    </div>
                    <div class="h-2.5 w-full rounded-full overflow-hidden" style="background-color: var(--sb-background);">
                      <div class="h-full rounded-full" style="width: 70%; background-color: #E3BE6A;"></div>
                    </div>
                  </div>

                  <div class="space-y-1.5">
                    <div class="flex items-center justify-between text-xs font-medium">
                      <span class="text-[var(--sb-text)]">Exam Ready · Light Maintenance</span>
                      <span style="color: var(--sb-success-text);">80–100%</span>
                    </div>
                    <div class="h-2.5 w-full rounded-full overflow-hidden" style="background-color: var(--sb-background);">
                      <div class="h-full rounded-full" style="width: 90%; background-color: var(--sb-sage);"></div>
                    </div>
                  </div>
                </div>

                <div class="pt-3 border-t flex flex-wrap items-center gap-2 text-[11px]" style="border-color: var(--sb-border); color: var(--sb-muted);">
                  <span class="rounded-full px-2.5 py-1 bg-white border" style="border-color: var(--sb-border);">Page-cited grounding</span>
                  <span class="rounded-full px-2.5 py-1 bg-white border" style="border-color: var(--sb-border);">No fabricated scores</span>
                  <span class="rounded-full px-2.5 py-1 bg-white border" style="border-color: var(--sb-border);">War-Room auto-priority</span>
                </div>
              </div>
            </div>
          </div>
        </div>
      </section>

      <!-- 5. CHARACTER SHOWCASE -->
      <section id="companions" class="border-t border-[var(--sb-border)] py-16 sm:py-24" sbReveal>
        <div class="mx-auto max-w-6xl px-5 sm:px-8">
          <div class="max-w-2xl space-y-2">
            <p class="text-xs font-semibold uppercase tracking-[0.04em]" style="color: var(--sb-primary);">Study Companions</p>
            <h2 class="section-headline text-[var(--sb-text)]">
              Meet the quiet study crew beside every step.
            </h2>
            <p class="text-sm sm:text-base leading-relaxed text-[var(--sb-muted)]">
              Each companion supports a specific part of your workflow without cluttering your screen—and you can hide illustrations anytime in Settings.
            </p>
          </div>

          <div class="mt-10 grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-5">
            @for (char of characters; track char.id) {
              <article class="sb-card-interactive flex flex-col justify-between rounded-2xl border bg-white p-4 shadow-[var(--sb-shadow-sm)]" style="border-color: var(--sb-border);">
                <div>
                  <div
                    class="mb-4 flex h-36 items-end justify-center rounded-xl p-2.5"
                    [style.background]="char.surface"
                  >
                    <img
                      [src]="char.image"
                      [alt]="char.alt"
                      class="max-h-32 w-auto object-contain select-none"
                      loading="lazy"
                    />
                  </div>
                  <span
                    class="inline-flex rounded-full px-2.5 py-0.5 text-[11px] font-medium"
                    [style.background]="char.surface"
                    [style.color]="char.badgeColor"
                  >
                    {{ char.role }}
                  </span>
                  <h3 class="mt-2.5 mb-0 text-[0.98rem] font-semibold text-[var(--sb-text)]">
                    {{ char.name }}
                  </h3>
                  <p class="mt-1 mb-0 text-xs leading-relaxed text-[var(--sb-muted)]">
                    {{ char.personality }}
                  </p>
                </div>
                <p class="mt-3.5 pt-3 border-t text-[11px] font-medium text-[var(--sb-muted)] m-0" style="border-color: var(--sb-border);">
                  {{ char.focus }}
                </p>
              </article>
            }
          </div>
        </div>
      </section>

      <!-- 6. FAQ SECTION -->
      <section id="faq" class="border-t border-[var(--sb-border)] bg-white/70 py-16 sm:py-24" sbReveal>
        <div class="mx-auto max-w-3xl px-5 sm:px-8">
          <div class="text-center space-y-2">
            <p class="text-xs font-semibold uppercase tracking-[0.04em]" style="color: var(--sb-primary);">FAQ</p>
            <h2 class="section-headline text-[var(--sb-text)]">
              Clear answers before you start.
            </h2>
          </div>

          <div class="mt-10 space-y-3">
            @for (item of faqs; track item.question; let i = $index) {
              <div
                class="rounded-2xl border bg-white overflow-hidden transition-colors"
                [style.border-color]="openFaqIndex() === i ? 'var(--sb-border-strong)' : 'var(--sb-border)'"
              >
                <button
                  type="button"
                  class="flex w-full items-center justify-between gap-4 px-5 py-4 text-left text-sm sm:text-[0.95rem] font-medium text-[var(--sb-text)] bg-transparent border-0 cursor-pointer hover:bg-[var(--sb-background)]/60 transition-colors"
                  [attr.aria-expanded]="openFaqIndex() === i"
                  (click)="toggleFaq(i)"
                >
                  <span>{{ item.question }}</span>
                  <lucide-icon
                    [img]="ChevronDownIcon"
                    class="w-4 h-4 shrink-0 text-[var(--sb-muted)] transition-transform duration-200"
                    [class.rotate-180]="openFaqIndex() === i"
                    aria-hidden="true"
                  />
                </button>
                @if (openFaqIndex() === i) {
                  <div class="border-t px-5 py-4 text-sm leading-relaxed text-[var(--sb-muted)] sb-animate-enter" style="border-color: var(--sb-border);">
                    {{ item.answer }}
                  </div>
                }
              </div>
            }
          </div>
        </div>
      </section>

      <!-- 7. FINAL CTA -->
      <section class="border-t border-[var(--sb-border)] py-16 sm:py-24" sbReveal>
        <div class="mx-auto max-w-5xl px-5 sm:px-8">
          <div class="sb-surface-wash relative overflow-hidden p-8 sm:p-12">
            <div class="pointer-events-none absolute -top-12 -right-12 h-48 w-48 rounded-full blur-3xl opacity-50" style="background-color: var(--sb-lavender);"></div>
            <div class="relative flex flex-col items-start justify-between gap-8 md:flex-row md:items-center">
              <div class="max-w-xl space-y-3">
                <p class="text-xs font-semibold uppercase tracking-[0.04em] m-0" style="color: var(--sb-primary);">Ready when you are</p>
                <h2 class="section-headline text-[var(--sb-text)]">
                  Bring your syllabus into StudyBloom today.
                </h2>
                <p class="text-sm sm:text-base leading-relaxed text-[var(--sb-muted)] m-0">
                  Create your student workspace in under a minute, upload your first PDF, and build a calm plan toward your next exam.
                </p>
                <div class="flex flex-wrap items-center gap-3 pt-2">
                  @if (auth.isAuthenticated()) {
                    <sb-primary-button size="lg" (clicked)="goTo('/dashboard')">
                      Go to Dashboard
                    </sb-primary-button>
                  } @else {
                    <sb-primary-button size="lg" (clicked)="goTo('/register')">
                      Get Started
                    </sb-primary-button>
                    <sb-secondary-button size="lg" tone="neutral" (clicked)="goTo('/login')">
                      Student Login
                    </sb-secondary-button>
                  }
                </div>
              </div>

              @if (!prefs.hideCharacters()) {
                <div class="shrink-0 self-center md:self-end">
                  <img
                    src="assets/characters/welcome/welcome-happy.png"
                    alt="Anni smiling"
                    class="h-36 sm:h-40 w-auto object-contain select-none"
                    loading="lazy"
                  />
                </div>
              }
            </div>
          </div>
        </div>
      </section>
    </sb-public-shell>
  `,
  styles: [
    `
      .hero-backdrop {
        background:
          radial-gradient(600px circle at 12% 18%, rgba(239, 234, 248, 0.72), transparent 60%),
          radial-gradient(520px circle at 88% 24%, rgba(230, 243, 240, 0.68), transparent 58%),
          var(--sb-background);
      }
      .hero-headline {
        font-size: var(--sb-text-hero);
        line-height: 1.1;
        font-weight: 600;
        letter-spacing: -0.03em;
      }
      .section-headline {
        font-size: clamp(1.5rem, 2.5vw, 2rem);
        line-height: 1.22;
        font-weight: 600;
        letter-spacing: -0.022em;
      }
      .hero-stage {
        background: linear-gradient(160deg, rgba(255, 255, 255, 0.96) 0%, rgba(248, 245, 252, 0.95) 100%);
        border-color: rgba(217, 207, 226, 0.7);
      }
    `,
  ],
})
export class LandingComponent {
  protected readonly auth = inject(AuthStore);
  protected readonly prefs = inject(PreferencesStore);
  private readonly router = inject(Router);

  protected readonly ArrowRightIcon = ArrowRight;
  protected readonly ChevronDownIcon = ChevronDown;
  protected readonly CheckCircleIcon = CheckCircle2;
  protected readonly ShieldCheckIcon = ShieldCheck;
  protected readonly FlameIcon = Flame;
  protected readonly FileTextIcon = FileText;
  protected readonly SparklesIcon = Sparkles;
  protected readonly LayersIcon = Layers;

  readonly openFaqIndex = signal<number | null>(0);

  readonly characters: CharacterIntro[] = [
    {
      id: 'anni',
      name: 'Anni',
      role: 'Welcome Companion',
      personality: 'Warm and organized. Helps you settle into each session without overwhelm.',
      focus: 'Onboarding & Dashboard',
      image: 'assets/characters/welcome/welcome-waving.png',
      alt: 'Anni waving with a notebook',
      surface: 'var(--sb-lavender)',
      badgeColor: 'var(--sb-primary)',
    },
    {
      id: 'manii',
      name: 'Manii',
      role: 'Learning Guide',
      personality: 'Calm and methodical. Explains complex concepts step by step from your notes.',
      focus: 'Syllabus, Tutor & Studio',
      image: 'assets/characters/learning/learning-explaining.png',
      alt: 'Manii with glasses and a mint scarf explaining notes',
      surface: 'var(--sb-sage-soft)',
      badgeColor: 'var(--sb-sage)',
    },
    {
      id: 'vishu',
      name: 'Vishu',
      role: 'Quiz & Challenge',
      personality: 'Energetic and encouraging. Keeps drills, streaks, and peer battles lively.',
      focus: 'Quizzes, Practice & Battles',
      image: 'assets/characters/quiz/quiz-cheering.png',
      alt: 'Vishu cheering in a coral jacket',
      surface: 'var(--sb-coral-soft)',
      badgeColor: 'var(--sb-error-text)',
    },
    {
      id: 'sora',
      name: 'Sora',
      role: 'Focus Partner',
      personality: 'Focused and sharp. Sits beside you through exam sprints and deep revision blocks.',
      focus: 'Exam War-Room & Planning',
      image: 'assets/characters/coding/coding-laptop.png',
      alt: 'Sora in a lavender hoodie holding a laptop',
      surface: 'var(--sb-lavender)',
      badgeColor: 'var(--sb-primary)',
    },
    {
      id: 'pip',
      name: 'Pip',
      role: 'Flower Mascot',
      personality: 'StudyBloom’s tiny blossom emblem. Marks empty states and quiet loading moments.',
      focus: 'Brand & Empty States',
      image: 'assets/characters/expressions/pip-happy.png',
      alt: 'Pip the StudyBloom flower mascot',
      surface: 'var(--sb-background)',
      badgeColor: 'var(--sb-primary)',
    },
  ];

  readonly features: FeatureHighlight[] = [
    {
      title: 'AI Tutor',
      tag: 'Page-Cited RAG',
      description: 'Switch between Explain and Socratic modes grounded strictly in your uploaded PDFs with filename and page citations.',
      accent: 'var(--sb-lavender)',
      iconColor: 'var(--sb-primary)',
      icon: Sparkles,
    },
    {
      title: 'Learning Studio',
      tag: 'Structured Notes',
      description: 'Step-by-step concept breakdowns, concrete examples, prerequisite links, and validated Mermaid diagrams.',
      accent: 'var(--sb-sage-soft)',
      iconColor: 'var(--sb-sage)',
      icon: BookOpen,
    },
    {
      title: 'Flashcards',
      tag: 'SM-2 Repetition',
      description: 'Review cards with type-and-verify recall checking and Again, Hard, Good, and Easy SM-2 intervals.',
      accent: 'var(--sb-coral-soft)',
      iconColor: 'var(--sb-error-text)',
      icon: Layers,
    },
    {
      title: 'PYQ Analyzer',
      tag: 'Exam Trends',
      description: 'Extract questions from previous-year papers, map them to syllabus topics, and inspect historical frequency.',
      accent: 'var(--sb-lavender)',
      iconColor: 'var(--sb-primary)',
      icon: FileSearch,
    },
    {
      title: 'Adaptive Practice',
      tag: 'Prerequisite-Aware',
      description: 'Three correct answers step difficulty up; two misses step down and point straight to weak prerequisites.',
      accent: 'var(--sb-sage-soft)',
      iconColor: 'var(--sb-sage)',
      icon: TrendingUp,
    },
    {
      title: 'Study Planner',
      tag: 'Smart Schedule',
      description: 'Prioritizes daily study tasks by weakness, difficulty, and PYQ weight within your real daily study budget.',
      accent: 'var(--sb-coral-soft)',
      iconColor: 'var(--sb-error-text)',
      icon: Calendar,
    },
    {
      title: 'Exam War-Room',
      tag: 'Last 24h Focus',
      description: 'Surfaces weak topics, key definitions, and one-page revision sheets when an exam is right around the corner.',
      accent: 'var(--sb-lavender)',
      iconColor: 'var(--sb-primary)',
      icon: Flame,
    },
    {
      title: 'Peer Battle',
      tag: 'Live WebSocket',
      description: 'Join timed multiplayer quiz rooms with live participant status and server-authoritative scoring.',
      accent: 'var(--sb-sage-soft)',
      iconColor: 'var(--sb-sage)',
      icon: Swords,
    },
  ];

  readonly workflow: JourneyStep[] = [
    {
      step: '01',
      title: 'Upload Syllabus & PYQs',
      description: 'Import your course syllabus, lecture notes, handwritten scans, or previous-year question PDFs.',
    },
    {
      step: '02',
      title: 'Review Your Topic Map',
      description: 'Decompose courses into units, topics, learning objectives, and prerequisite links you can edit anytime.',
    },
    {
      step: '03',
      title: 'Learn & Practice Actively',
      description: 'Study structured explanations, query the cited AI Tutor, review SM-2 flashcards, and solve adaptive quizzes.',
    },
    {
      step: '04',
      title: 'Track Exam Readiness',
      description: 'Watch deterministic mastery move from Red to Green and let Study Planner guide your final revision.',
    },
  ];

  readonly faqs: FaqItem[] = [
    {
      question: 'How does StudyBloom calculate mastery scores?',
      answer:
        'Mastery is computed deterministically in the backend from quiz accuracy, AI Examiner rubric evaluations, recency, and repeated mistakes—never invented arbitrarily by a language model.',
    },
    {
      question: 'Does the AI Tutor use my own uploaded notes?',
      answer:
        'Yes. Uploaded PDFs are processed page by page into chunks owned strictly by your student account. Explain and Socratic modes cite exact filenames and page numbers when matching notes exist, and tell you plainly when your notes do not cover a question.',
    },
    {
      question: 'Are my uploaded documents private?',
      answer:
        'Every document, note, flashcard, quiz attempt, and chat session is protected by session cookies, CSRF protection, and service-layer ownership checks tied to your student account.',
    },
    {
      question: 'Does PYQ frequency guarantee what will appear on an exam?',
      answer:
        'No. StudyBloom surfaces historical topic frequency from past papers to help prioritize revision, never claiming guaranteed future exam questions.',
    },
    {
      question: 'Can I turn off animations or character illustrations while studying?',
      answer:
        'Yes. You can toggle Reduced Motion and Hide Character Illustrations anytime from your Settings page, and StudyBloom also respects your system prefers-reduced-motion setting.',
    },
  ];

  toggleFaq(index: number): void {
    this.openFaqIndex.update((current) => (current === index ? null : index));
  }

  goTo(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
