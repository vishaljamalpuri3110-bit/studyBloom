import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { Router } from '@angular/router';
import { AuthStore } from '../../core/auth/auth.store';
import { PrimaryButtonComponent, ScrollRevealDirective, SecondaryButtonComponent } from '../../shared/ui';
import { PublicShellComponent } from './public-shell.component';

interface FeatureGroup {
  category: string;
  items: {
    name: string;
    summary: string;
    details: string[];
    accent: string;
  }[];
}

@Component({
  selector: 'sb-features-page',
  standalone: true,
  imports: [
    CommonModule,
    PublicShellComponent,
    PrimaryButtonComponent,
    SecondaryButtonComponent,
    ScrollRevealDirective,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <sb-public-shell>
      <section class="py-14 sm:py-20">
        <div class="mx-auto max-w-6xl px-5 sm:px-8">
          <div class="grid grid-cols-1 items-center gap-8 lg:grid-cols-12 sb-animate-enter">
            <div class="lg:col-span-8 space-y-4">
              <p class="text-xs font-semibold text-[var(--sb-primary)]">Features</p>
              <h1 class="text-3xl sm:text-4xl font-semibold tracking-tight text-[var(--sb-text)]">
                Built around the way students actually prepare for exams.
              </h1>
              <p class="max-w-2xl text-base leading-relaxed text-[var(--sb-muted)]">
                Instead of isolated chatbots or generic to-do lists, every capability in StudyBloom reads from and writes to the same topic graph, notes archive, and deterministic mastery engine.
              </p>
            </div>
            <div class="lg:col-span-4 flex justify-start lg:justify-end">
              <img
                src="assets/characters/learning/learning-explaining.png"
                alt="Manii explaining study features"
                class="h-44 w-auto object-contain select-none"
              />
            </div>
          </div>

          <div class="mt-12 space-y-12">
            @for (group of groups; track group.category) {
              <section class="space-y-5" sbReveal>
                <h2 class="text-xl font-semibold text-[var(--sb-text)] border-b border-[var(--sb-border)] pb-3">
                  {{ group.category }}
                </h2>
                <div class="grid grid-cols-1 gap-5 md:grid-cols-2">
                  @for (item of group.items; track item.name) {
                    <article class="sb-card-interactive rounded-2xl border border-[var(--sb-border)] bg-white p-6 space-y-3">
                      <div class="flex items-center gap-2.5">
                        <span
                          class="h-2.5 w-2.5 rounded-full shrink-0"
                          [style.background]="item.accent"
                        ></span>
                        <h3 class="text-base font-semibold text-[var(--sb-text)]">
                          {{ item.name }}
                        </h3>
                      </div>
                      <p class="text-sm leading-relaxed text-[var(--sb-muted)]">
                        {{ item.summary }}
                      </p>
                      <ul class="space-y-1.5 pt-1 text-xs text-[var(--sb-text)]">
                        @for (detail of item.details; track detail) {
                          <li class="flex items-start gap-2">
                            <span class="mt-1.5 h-1 w-1 rounded-full bg-[var(--sb-primary)] shrink-0"></span>
                            <span>{{ detail }}</span>
                          </li>
                        }
                      </ul>
                    </article>
                  }
                </div>
              </section>
            }
          </div>

          <div class="mt-16 rounded-3xl border border-[var(--sb-border)] bg-white p-8 flex flex-col sm:flex-row items-start sm:items-center justify-between gap-6" sbReveal>
            <div class="space-y-1.5">
              <h2 class="text-xl font-semibold text-[var(--sb-text)]">Start organizing your semester</h2>
              <p class="text-sm text-[var(--sb-muted)]">Upload a syllabus PDF and watch your topic roadmap take shape.</p>
            </div>
            <div class="flex flex-wrap gap-3 shrink-0">
              @if (auth.isAuthenticated()) {
                <sb-primary-button (clicked)="goTo('/dashboard')">Open Dashboard</sb-primary-button>
              } @else {
                <sb-primary-button (clicked)="goTo('/register')">Get Started</sb-primary-button>
                <sb-secondary-button (clicked)="goTo('/login')">Login</sb-secondary-button>
              }
            </div>
          </div>
        </div>
      </section>
    </sb-public-shell>
  `,
})
export class FeaturesPageComponent {
  protected readonly auth = inject(AuthStore);
  private readonly router = inject(Router);

  readonly groups: FeatureGroup[] = [
    {
      category: 'Syllabus & Document Intelligence',
      items: [
        {
          name: 'Syllabus Decomposition',
          summary: 'Extract page-aware text from syllabus PDFs and structure units, topics, learning objectives, and prerequisites.',
          details: [
            'Edit and approve topics before saving',
            'Automatic prerequisite mapping inside each subject',
          ],
          accent: 'var(--sb-primary)',
        },
        {
          name: 'PYQ Analyzer',
          summary: 'Analyze previous-year question papers to map recurring topics and inspect historical frequency charts.',
          details: [
            'Links questions directly to syllabus topics',
            'Surfaces trend insights without claiming guaranteed exam predictions',
          ],
          accent: 'var(--sb-coral)',
        },
        {
          name: 'Handwritten OCR & YouTube Notes',
          summary: 'Convert photographed notebook pages and permitted video transcripts into clean structured study notes.',
          details: [
            'Explicit source citations back to pages or transcripts',
            'Generates flashcards and quiz drafts from extracted material',
          ],
          accent: 'var(--sb-success-border)',
        },
        {
          name: 'Page-Cited RAG Tutor',
          summary: 'Ask questions in Explain Mode for clear walkthroughs or Socratic Mode for guided hints.',
          details: [
            'Retrieves strictly your own uploaded document chunks via pgvector',
            'States clearly when uploaded notes do not contain an answer',
          ],
          accent: 'var(--sb-primary)',
        },
      ],
    },
    {
      category: 'Active Practice & Exam Readiness',
      items: [
        {
          name: 'Deterministic Mastery & Knowledge Graph',
          summary: 'Visualizes topic prerequisites and Red / Amber / Green mastery calculated directly from your real attempts.',
          details: [
            'Locks or warns when prerequisite topics remain below threshold',
            'Stores historical progress scores over time',
          ],
          accent: 'var(--sb-success-border)',
        },
        {
          name: 'SM-2 Flashcards & Adaptive Quizzes',
          summary: 'Schedule card reviews accurately while quizzes adjust difficulty dynamically based on streaks.',
          details: [
            'Again, Hard, Good, Easy SM-2 intervals',
            'AI Examiner rubric feedback for written answers out of 10',
          ],
          accent: 'var(--sb-coral)',
        },
        {
          name: 'Study Planner & War-Room (<24h)',
          summary: 'Ranks daily tasks by topic weakness, study estimate, and PYQ weight, switching into War-Room before exams.',
          details: [
            'Surfaces Red-zone topics and one-page revision sheets',
            'Full-screen exam simulation with countdown & autosave',
          ],
          accent: 'var(--sb-primary)',
        },
        {
          name: 'AI Examiner, Viva & Peer Battle',
          summary: 'Evaluate written answers against a clear rubric, practice oral viva follow-ups, and join real-time quiz rooms.',
          details: [
            'Criterion-based answer feedback with missing-point breakdowns',
            'WebSocket peer quiz rooms with server-authoritative scoring',
          ],
          accent: 'var(--sb-success-border)',
        },
      ],
    },
  ];

  goTo(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
