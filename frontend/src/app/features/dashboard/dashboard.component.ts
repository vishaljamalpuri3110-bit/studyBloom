import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import {
  LucideAngularModule,
  BookOpen,
  FileUp,
  Layers,
  FileSearch,
  GraduationCap,
  ArrowRight,
  Clock,
  Flame,
} from 'lucide-angular';
import { AuthStore } from '../../core/auth/auth.store';
import { PreferencesStore } from '../../core/preferences/preferences.store';
import {
  AppShellComponent,
  LoadingStateComponent,
  PageHeaderComponent,
  PrimaryButtonComponent,
  ProgressRingComponent,
  SecondaryButtonComponent,
  StudyCardComponent,
  TopicCardComponent,
  resolveCompanionAsset,
} from '../../shared/ui';
import { DashboardDataService } from './dashboard.data';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [
    LucideAngularModule,
    AppShellComponent,
    PageHeaderComponent,
    StudyCardComponent,
    PrimaryButtonComponent,
    SecondaryButtonComponent,
    ProgressRingComponent,
    TopicCardComponent,
    LoadingStateComponent,
  ],
  template: `
    <sb-app-shell
      pageTitle="Dashboard"
      [displayName]="studentName()"
      [examGoal]="examGoalLabel()"
      [xp]="user()?.xp ?? 0"
      [streak]="user()?.currentStreak ?? 0"
      (logoutRequested)="auth.logout()"
    >
      <sb-page-header
        [title]="greetingTitle()"
        [subtitle]="greetingSubtitle()"
      >
        @if (hasSubjects()) {
          <div actions class="flex items-center gap-2.5">
            <sb-secondary-button size="sm" tone="neutral" (clicked)="go('/subjects')">
              <lucide-icon [img]="BookIcon" class="w-4 h-4" aria-hidden="true" />
              <span>My Subjects</span>
            </sb-secondary-button>
          </div>
        }
      </sb-page-header>

      @if (data.loading()) {
        <div class="space-y-6">
          <sb-loading-state label="Loading your study workspace..." />
        </div>
      } @else if (!hasSubjects()) {
        <div class="space-y-8">
          <!-- Unified Welcome Hero -->
          <section
            class="sb-surface-wash p-6 sm:p-8 flex flex-col md:flex-row md:items-center md:justify-between gap-6"
            aria-label="Welcome guide"
          >
            <div class="flex-1 min-w-0 max-w-xl">
              <p class="text-xs font-medium m-0 mb-2" style="color: var(--sb-primary);">
                Anni · Study Companion
              </p>
              <h2 class="sb-section-title m-0 mb-2">
                Set up your first subject to begin
              </h2>
              <p class="text-sm m-0 mb-5 leading-relaxed" style="color: var(--sb-muted);">
                {{ welcomeMessage() }}
              </p>
              <div class="flex flex-wrap items-center gap-3">
                <sb-primary-button (clicked)="go('/subjects')">
                  <lucide-icon [img]="BookIcon" class="w-4 h-4" aria-hidden="true" />
                  <span>Create Subject</span>
                </sb-primary-button>
                <sb-secondary-button tone="neutral" (clicked)="go('/syllabus')">
                  <lucide-icon [img]="UploadIcon" class="w-4 h-4" aria-hidden="true" />
                  <span>Upload Syllabus</span>
                </sb-secondary-button>
              </div>
            </div>

            @if (!prefs.hideCharacters() && !heroImageFailed()) {
              <div class="shrink-0 self-center md:self-end flex justify-center">
                <img
                  [src]="anniPortraitSrc"
                  alt="Anni welcoming you to StudyBloom"
                  class="h-44 sm:h-48 w-auto object-contain block select-none"
                  (error)="heroImageFailed.set(true)"
                />
              </div>
            }
          </section>

          <!-- Consistent Journey Cards -->
          <section aria-labelledby="sb-workflow-heading">
            <h2 id="sb-workflow-heading" class="sb-section-title mb-4">
              How StudyBloom works
            </h2>
            <div class="grid grid-cols-1 md:grid-cols-3 gap-5">
              @for (step of journeySteps; track step.route) {
                <sb-study-card padding="md" [interactive]="true">
                  <div class="flex flex-col justify-between h-full gap-5">
                    <div>
                      <div class="flex items-center gap-2 mb-2">
                        <span
                          class="w-2 h-2 rounded-full shrink-0"
                          [style.background-color]="step.dotColor"
                          aria-hidden="true"
                        ></span>
                        <span class="sb-label">{{ step.stepLabel }}</span>
                      </div>
                      <h3 class="sb-card-title mb-2">{{ step.title }}</h3>
                      <p class="text-sm m-0 leading-relaxed" style="color: var(--sb-muted);">
                        {{ step.description }}
                      </p>
                    </div>
                    <div>
                      <sb-secondary-button size="sm" tone="neutral" (clicked)="go(step.route)">
                        <span>{{ step.cta }}</span>
                        <lucide-icon [img]="ArrowIcon" class="w-3.5 h-3.5" aria-hidden="true" />
                      </sb-secondary-button>
                    </div>
                  </div>
                </sb-study-card>
              }
            </div>
          </section>

          <!-- Calm Quick Access -->
          <section aria-labelledby="sb-quick-tools-heading">
            <h2 id="sb-quick-tools-heading" class="sb-section-title mb-4">Quick access</h2>
            <div class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
              @for (tool of quickTools; track tool.route) {
                <button
                  type="button"
                  class="sb-card-interactive flex items-center gap-3 p-4 rounded-2xl border text-left cursor-pointer"
                  style="background-color: var(--sb-surface); border-color: var(--sb-border); color: var(--sb-text); box-shadow: var(--sb-shadow-sm);"
                  (click)="go(tool.route)"
                >
                  <span
                    class="w-9 h-9 rounded-xl flex items-center justify-center shrink-0"
                    style="background-color: var(--sb-surface-muted); color: var(--sb-primary);"
                  >
                    <lucide-icon [img]="tool.icon" class="w-4 h-4" aria-hidden="true" />
                  </span>
                  <span class="min-w-0">
                    <span class="block text-sm font-semibold leading-snug">{{ tool.label }}</span>
                    <span class="block text-xs mt-0.5 leading-snug" style="color: var(--sb-muted);">{{ tool.hint }}</span>
                  </span>
                </button>
              }
            </div>
          </section>
        </div>
      } @else {
        <div class="space-y-8">
          <!-- Populated Welcome Hero & Upcoming Exam -->
          <div class="grid grid-cols-1 lg:grid-cols-3 gap-5">
            <section
              class="lg:col-span-2 sb-surface-wash p-6 sm:p-7 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-5"
            >
              <div class="flex-1 min-w-0">
                <p class="text-xs font-medium m-0 mb-1.5" style="color: var(--sb-primary);">
                  Anni · Daily Check-in
                </p>
                <p class="text-[0.95rem] m-0 mb-4 leading-relaxed" style="color: var(--sb-text);">
                  {{ welcomeMessage() }}
                </p>
                @if (summary()?.continueLearning; as topic) {
                  <sb-primary-button size="sm" (clicked)="go('/learn/' + topic.topicId)">
                    <span>Continue: {{ topic.title }}</span>
                    <lucide-icon [img]="ArrowIcon" class="w-3.5 h-3.5" aria-hidden="true" />
                  </sb-primary-button>
                } @else {
                  <sb-primary-button size="sm" (clicked)="go('/study-planner')">
                    <span>Open Study Planner</span>
                    <lucide-icon [img]="ArrowIcon" class="w-3.5 h-3.5" aria-hidden="true" />
                  </sb-primary-button>
                }
              </div>

              @if (!prefs.hideCharacters() && !heroImageFailed()) {
                <img
                  [src]="anniPortraitSrc"
                  alt="Anni study companion"
                  class="h-32 w-auto object-contain shrink-0 self-center select-none"
                  (error)="heroImageFailed.set(true)"
                />
              }
            </section>

            <sb-study-card title="Upcoming Exam" subtitle="Countdown & focus" accent="coral">
              @if (nextExam(); as exam) {
                <div class="flex items-center justify-between gap-3">
                  <div class="min-w-0">
                    <p class="m-0 font-semibold text-base truncate" style="color: var(--sb-text);">{{ exam.subjectName }}</p>
                    <p class="sb-label m-0 mt-0.5">{{ exam.examDate }}</p>
                  </div>
                  <div
                    class="px-3 py-1.5 rounded-full text-xs font-semibold inline-flex items-center gap-1.5 shrink-0"
                    style="background-color: var(--sb-coral-soft); color: var(--sb-error-text);"
                  >
                    <lucide-icon [img]="FlameIcon" class="w-3.5 h-3.5" aria-hidden="true" />
                    <span>{{ exam.daysRemaining }}d left</span>
                  </div>
                </div>
                @if (exam.isWarRoomActive) {
                  <div class="mt-4">
                    <sb-primary-button size="sm" [fullWidth]="true" (clicked)="go('/war-room')">
                      Open Exam War-Room
                    </sb-primary-button>
                  </div>
                }
              } @else {
                <p class="text-sm m-0 mb-4" style="color: var(--sb-muted);">No exam date scheduled yet.</p>
                <sb-secondary-button size="sm" tone="neutral" (clicked)="go('/study-planner')">
                  Set Exam Date
                </sb-secondary-button>
              }
            </sb-study-card>
          </div>

          <!-- Today's Study Plan & Revision Centre -->
          <div class="grid grid-cols-1 lg:grid-cols-3 gap-5">
            <sb-study-card title="Today's Learning" subtitle="Planned study sessions" class="lg:col-span-2">
              @if (todaysPlan().length === 0) {
                <p class="text-sm m-0 mb-4" style="color: var(--sb-muted);">
                  Your day is open! Create a study plan to get started.
                </p>
                <sb-secondary-button size="sm" tone="neutral" (clicked)="go('/study-planner')">
                  Create Study Plan
                </sb-secondary-button>
              } @else {
                <ul class="list-none m-0 p-0 divide-y" style="border-color: var(--sb-border);">
                  @for (task of todaysPlan(); track task.id) {
                    <li class="py-3 flex items-center justify-between gap-3">
                      <div class="min-w-0">
                        <p class="m-0 text-sm font-semibold" style="color: var(--sb-text);">{{ task.topicTitle }}</p>
                        <p class="sb-label m-0">{{ task.subjectName }}</p>
                      </div>
                      <div class="flex items-center gap-3 shrink-0">
                        <span class="sb-label inline-flex items-center gap-1">
                          <lucide-icon [img]="ClockIcon" class="w-3.5 h-3.5" aria-hidden="true" />
                          {{ task.plannedMinutes }}m
                        </span>
                        <sb-secondary-button size="sm" tone="neutral" (clicked)="go('/learn/' + task.topicId)">
                          {{ task.completed ? 'Review' : 'Start' }}
                        </sb-secondary-button>
                      </div>
                    </li>
                  }
                </ul>
              }
            </sb-study-card>

            <sb-study-card title="Revision Centre" subtitle="Flashcards waiting for you" accent="sage">
              <div class="flex flex-col justify-between gap-4">
                <div>
                  <p class="m-0 text-3xl font-semibold tracking-tight" style="color: var(--sb-text);">
                    {{ summary()?.dueFlashcardsCount ?? 0 }}
                  </p>
                  <p class="sb-label m-0 mt-1">Cards ready to review</p>
                </div>
                <sb-secondary-button size="sm" tone="lavender" (clicked)="go('/flashcards')">
                  Review Flashcards
                </sb-secondary-button>
              </div>
            </sb-study-card>
          </div>

          <!-- Subject Progress (Open Section) -->
          <section aria-labelledby="sb-subject-progress-heading" class="pt-4 border-t" style="border-color: var(--sb-border);">
            <div class="flex items-center justify-between gap-2 mb-4">
              <h2 id="sb-subject-progress-heading" class="sb-section-title m-0">Active Subjects</h2>
              <button
                type="button"
                class="text-xs font-semibold border-0 bg-transparent cursor-pointer hover:underline"
                style="color: var(--sb-primary);"
                (click)="go('/subjects')"
              >
                View all →
              </button>
            </div>
            <div class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
              @for (subj of subjects(); track subj.subjectId) {
                <sb-study-card [title]="subj.name" [subtitle]="subj.topicsCompleted + ' / ' + subj.totalTopics + ' topics done'" [interactive]="true">
                  <div class="flex items-center justify-between gap-4">
                    <sb-progress-ring [value]="subj.readinessScore" label="Prepared" />
                    <sb-secondary-button size="sm" tone="neutral" (clicked)="go('/subjects/' + subj.subjectId)">
                      Continue
                    </sb-secondary-button>
                  </div>
                </sb-study-card>
              }
            </div>
          </section>

          @if (weakTopics().length > 0) {
            <section aria-labelledby="sb-weak-topics-heading" class="pt-4 border-t" style="border-color: var(--sb-border);">
              <div class="flex items-center justify-between gap-2 mb-3">
                <h2 id="sb-weak-topics-heading" class="sb-section-title m-0">Areas to Revise</h2>
                <button
                  type="button"
                  class="text-xs font-semibold border-0 bg-transparent cursor-pointer hover:underline"
                  style="color: var(--sb-primary);"
                  (click)="go('/war-room')"
                >
                  Open Exam War-Room →
                </button>
              </div>
              <ul class="list-none m-0 p-0 divide-y" style="border-color: var(--sb-border);">
                @for (wt of weakTopics(); track wt.topicId) {
                  <li class="py-3 flex flex-wrap items-center justify-between gap-3">
                    <div class="min-w-0">
                      <p class="m-0 text-sm font-semibold">{{ wt.title }}</p>
                      <p class="sb-label m-0 text-xs">{{ wt.unitLabel }} · {{ wt.estimatedMinutes }}m · Mastery {{ wt.masteryScore }}%</p>
                    </div>
                    <div class="flex items-center gap-2 shrink-0">
                      <sb-secondary-button size="sm" tone="lavender" (clicked)="go('/practice/' + wt.topicId)">
                        Quick Practice
                      </sb-secondary-button>
                      <sb-secondary-button size="sm" tone="neutral" (clicked)="go('/learn/' + wt.topicId)">
                        Study
                      </sb-secondary-button>
                    </div>
                  </li>
                }
              </ul>
            </section>
          }

          @if (topics().length > 0) {
            <section aria-labelledby="sb-topic-mastery-heading">
              <h2 id="sb-topic-mastery-heading" class="sb-section-title mb-4">Topic Mastery</h2>
              <div class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
                @for (topic of topics(); track topic.topicId) {
                  <sb-topic-card
                    [title]="topic.title"
                    [unitLabel]="topic.unitLabel"
                    [estimatedMinutes]="topic.estimatedMinutes"
                    [masteryScore]="topic.masteryScore"
                    [locked]="topic.locked"
                    [lockReason]="topic.lockReason ?? ''"
                    [completed]="topic.completed"
                    (selected)="go('/learn/' + topic.topicId)"
                  />
                }
              </div>
            </section>
          }

          @if (recentActivity().length > 0) {
            <sb-study-card title="Recent Activity" subtitle="Latest study sessions and assessments">
              <ul class="list-none m-0 p-0 divide-y" style="border-color: var(--sb-border);">
                @for (item of recentActivity(); track item.id) {
                  <li class="py-2.5 flex items-center justify-between gap-3 text-sm">
                    <span>{{ item.label }} — <span style="color: var(--sb-muted);">{{ item.subjectName }}</span></span>
                    <span class="sb-label shrink-0">{{ item.occurredAt }}</span>
                  </li>
                }
              </ul>
            </sb-study-card>
          }
        </div>
      }
    </sb-app-shell>
  `,
})
export class DashboardComponent implements OnInit {
  protected readonly data = inject(DashboardDataService);
  protected readonly auth = inject(AuthStore);
  protected readonly prefs = inject(PreferencesStore);
  private readonly router = inject(Router);

  protected readonly BookIcon = BookOpen;
  protected readonly UploadIcon = FileUp;
  protected readonly ArrowIcon = ArrowRight;
  protected readonly ClockIcon = Clock;
  protected readonly FlameIcon = Flame;

  protected readonly heroImageFailed = signal(false);
  protected readonly anniPortraitSrc = resolveCompanionAsset('anni', 'welcome', 'happy', 'portrait');

  protected readonly journeySteps = [
    {
      stepLabel: 'Step 1',
      title: 'Syllabus & PYQs',
      description: 'Upload your syllabus and past papers to map units, prerequisites, and recurring exam topics.',
      cta: 'Go to Syllabus',
      route: '/syllabus',
      dotColor: 'var(--sb-primary)',
    },
    {
      stepLabel: 'Step 2',
      title: 'Learn & Practice',
      description: 'Study structured concepts, review SM-2 flashcards, and ask grounded questions with page citations.',
      cta: 'Open AI Tutor',
      route: '/ai-tutor',
      dotColor: 'var(--sb-sage)',
    },
    {
      stepLabel: 'Step 3',
      title: 'Exam Readiness',
      description: 'Follow a daily study schedule weighted by weak topics, exam countdowns, and answer feedback.',
      cta: 'Open Study Planner',
      route: '/study-planner',
      dotColor: 'var(--sb-coral)',
    },
  ];

  protected readonly quickTools = [
    { label: 'Flashcards', hint: 'Spaced review', route: '/flashcards', icon: Layers },
    { label: 'PYQ Analyzer', hint: 'Past paper trends', route: '/pyq-analyzer', icon: FileSearch },
    { label: 'AI Examiner', hint: 'Answer feedback', route: '/ai-examiner', icon: GraduationCap },
    { label: 'Exam War-Room', hint: 'Last-minute focus', route: '/war-room', icon: Flame },
  ];

  protected readonly user = this.data.user;
  protected readonly summary = this.data.summary;
  protected readonly subjects = computed(() => this.summary()?.subjects ?? []);
  protected readonly topics = computed(() => this.summary()?.topics ?? []);
  protected readonly weakTopics = computed(() =>
    this.topics().filter((t) => !t.locked && t.masteryScore < 60).slice(0, 4)
  );
  protected readonly todaysPlan = computed(() => this.summary()?.todaysPlan ?? []);
  protected readonly recentActivity = computed(() => this.summary()?.recentActivity ?? []);
  protected readonly hasSubjects = computed(() => this.subjects().length > 0);
  protected readonly nextExam = computed(() => this.summary()?.upcomingExams?.[0] ?? null);

  protected readonly studentName = computed(() => this.user()?.displayName || 'Student');
  protected readonly examGoalLabel = computed(() => this.user()?.examGoal || 'Personal study space');

  protected readonly greetingTitle = computed(() => {
    const name = this.user()?.displayName;
    return name ? `Welcome back, ${name}` : 'Welcome to StudyBloom';
  });

  protected readonly greetingSubtitle = computed(() => {
    const goal = this.user()?.examGoal;
    if (goal) {
      return `Focused on ${goal}. Review today's plan or continue where you left off.`;
    }
    return 'Turn your syllabus into a personalised learning journey, practice actively, and become exam-ready.';
  });

  protected readonly welcomeMessage = computed(() => {
    if (!this.hasSubjects()) {
      return 'Start by creating a subject and uploading your syllabus PDF. StudyBloom will organize your units, prerequisites, and daily study schedule around your actual coursework.';
    }
    const due = this.summary()?.dueFlashcardsCount ?? 0;
    return due > 0
      ? `You have ${due} flashcards due for review and your daily study plan is ready.`
      : 'Your subjects are organized and ready. Pick up where you left off below.';
  });

  ngOnInit(): void {
    this.data.load();
  }

  protected go(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
