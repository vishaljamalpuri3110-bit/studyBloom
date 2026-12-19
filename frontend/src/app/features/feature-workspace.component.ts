import { Component, computed, inject } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthStore } from '../core/auth/auth.store';
import {
  AppShellComponent,
  CompanionCharacter,
  CompanionPose,
  MascotMessageComponent,
  PageHeaderComponent,
  PrimaryButtonComponent,
  SecondaryButtonComponent,
  StudyCardComponent,
} from '../shared/ui';

interface WorkspaceConfig {
  eyebrow: string;
  title: string;
  subtitle: string;
  character: CompanionCharacter;
  pose: CompanionPose;
  guidance: string;
  primaryLabel: string;
  primaryRoute: string;
}

const WORKSPACES: Record<string, WorkspaceConfig> = {
  subjects: {
    eyebrow: 'Curriculum',
    title: 'Subjects',
    subtitle: 'Organize your courses, target exam dates, and topic readiness in one place.',
    character: 'manii',
    pose: 'explaining',
    guidance: 'Create a subject first, then attach your syllabus PDF and previous-year question papers.',
    primaryLabel: 'Upload Syllabus PDF',
    primaryRoute: '/syllabus',
  },
  syllabus: {
    eyebrow: 'Syllabus & PYQ Intelligence',
    title: 'Syllabus & PDFs',
    subtitle: 'Upload lecture notes, syllabi, and past papers to decompose units and prerequisites.',
    character: 'manii',
    pose: 'explaining',
    guidance: 'Once your PDF is uploaded, StudyBloom extracts pages cleanly and lets you review the unit tree before saving.',
    primaryLabel: 'Back to Dashboard',
    primaryRoute: '/dashboard',
  },
  flashcards: {
    eyebrow: 'Spaced Repetition',
    title: 'Flashcards',
    subtitle: 'SM-2 scheduled review cards built from your syllabus topics and notes.',
    character: 'vishu',
    pose: 'celebrating',
    guidance: 'Rate each recall honestly with Again, Hard, Good, or Easy so intervals stay accurate.',
    primaryLabel: 'Back to Dashboard',
    primaryRoute: '/dashboard',
  },
  'ai-tutor': {
    eyebrow: 'Grounded RAG Tutor',
    title: 'AI Tutor',
    subtitle: 'Switch between step-by-step Explain Mode and hint-guided Socratic Mode with exact page citations.',
    character: 'manii',
    pose: 'thinking',
    guidance: 'Upload your lecture notes or syllabus first so answers cite exact filenames and page numbers.',
    primaryLabel: 'Upload Study Notes',
    primaryRoute: '/syllabus',
  },
  'ai-examiner': {
    eyebrow: 'Descriptive Assessment',
    title: 'AI Examiner',
    subtitle: 'Submit written answers against a rubric for structured point-by-point feedback.',
    character: 'manii',
    pose: 'explaining',
    guidance: 'Descriptive evaluations feed deterministically into your topic mastery score.',
    primaryLabel: 'Back to Dashboard',
    primaryRoute: '/dashboard',
  },
  'pyq-analyzer': {
    eyebrow: 'Historical Paper Trends',
    title: 'PYQ Analyzer',
    subtitle: 'Extract past exam questions, map them to syllabus topics, and inspect recurring themes.',
    character: 'manii',
    pose: 'explaining',
    guidance: 'Historical frequency helps prioritize revision, though past papers never guarantee future questions.',
    primaryLabel: 'Upload Past Paper',
    primaryRoute: '/syllabus',
  },
  'study-planner': {
    eyebrow: 'Exam Command Centre',
    title: 'Study Planner',
    subtitle: 'Prioritized daily sessions weighted by weak topics, estimated study time, and PYQ frequency.',
    character: 'manii',
    pose: 'encouraging',
    guidance: 'Add a subject and target exam date to build your personalised study queue.',
    primaryLabel: 'Manage Subjects',
    primaryRoute: '/subjects',
  },
  'war-room': {
    eyebrow: 'Last 24 Hours Mode',
    title: 'Exam War-Room',
    subtitle: 'High-priority red-zone topics, one-page revision sheets, and rapid drills when an exam is under 24 hours away.',
    character: 'vishu',
    pose: 'focused',
    guidance: 'War-Room automatically highlights urgent topics whenever a subject exam date is within 24 hours.',
    primaryLabel: 'Open Study Planner',
    primaryRoute: '/study-planner',
  },
  'coder-arena': {
    eyebrow: 'Sandboxed Coding Practice',
    title: 'Coder Arena',
    subtitle: 'Solve syllabus-linked programming exercises in a clean editor evaluated by a remote sandbox.',
    character: 'sora',
    pose: 'studying',
    guidance: 'Select a programming topic from your syllabus to load starter code and test cases.',
    primaryLabel: 'Back to Dashboard',
    primaryRoute: '/dashboard',
  },
  'viva-simulator': {
    eyebrow: 'Oral Assessment Prep',
    title: 'Viva Simulator',
    subtitle: 'Timed oral question rounds with progressive follow-up probes and constructive scoring.',
    character: 'vishu',
    pose: 'celebrating',
    guidance: 'Practice concise conceptual explanations under realistic follow-up questioning.',
    primaryLabel: 'Back to Dashboard',
    primaryRoute: '/dashboard',
  },
  'peer-battle': {
    eyebrow: 'Live Study Rooms',
    title: 'Peer Battle',
    subtitle: 'Challenge classmates in real-time synchronized topic quiz rooms.',
    character: 'vishu',
    pose: 'celebrating',
    guidance: 'Create or join a room code once subjects and practice questions are ready.',
    primaryLabel: 'Back to Dashboard',
    primaryRoute: '/dashboard',
  },
  profile: {
    eyebrow: 'Student Account',
    title: 'Profile',
    subtitle: 'Review your XP, study streak, earned badges, and exam goals.',
    character: 'anni',
    pose: 'welcome',
    guidance: 'Your progress, badges, and streak shields stay tied strictly to your student account.',
    primaryLabel: 'Back to Dashboard',
    primaryRoute: '/dashboard',
  },
  settings: {
    eyebrow: 'Comfort & Accessibility',
    title: 'Settings',
    subtitle: 'Adjust reduced motion, decorative companion visibility, and notification tone.',
    character: 'pip',
    pose: 'welcome',
    guidance: 'You can tailor motion comfort and companion visibility anytime without affecting your study data.',
    primaryLabel: 'Back to Dashboard',
    primaryRoute: '/dashboard',
  },
};

@Component({
  selector: 'app-feature-workspace',
  standalone: true,
  imports: [
    AppShellComponent,
    PageHeaderComponent,
    StudyCardComponent,
    MascotMessageComponent,
    PrimaryButtonComponent,
    SecondaryButtonComponent,
  ],
  template: `
    <sb-app-shell
      [pageTitle]="config().title"
      [displayName]="auth.user()?.displayName || 'Student'"
      [examGoal]="auth.user()?.examGoal || ''"
      [xp]="auth.user()?.xp ?? 0"
      [streak]="auth.user()?.currentStreak ?? 0"
      (logoutRequested)="auth.logout()"
    >
      <sb-page-header
        [eyebrow]="config().eyebrow"
        [title]="config().title"
        [subtitle]="config().subtitle"
      >
        <div actions>
          <sb-secondary-button size="sm" tone="neutral" (clicked)="go('/dashboard')">
            Dashboard
          </sb-secondary-button>
        </div>
      </sb-page-header>

      <div class="space-y-6">
        <sb-mascot-message
          [character]="config().character"
          [pose]="config().pose"
          expression="happy"
          variant="portrait"
          size="lg"
          [message]="config().guidance"
        />

        <sb-study-card [title]="config().title + ' Workspace'" subtitle="Ready for module integration">
          <p class="text-sm m-0 mb-5" style="color: var(--sb-muted);">
            This workspace is connected to the StudyBloom navigation shell and awaits its backend API integration.
          </p>
          <sb-primary-button size="sm" (clicked)="go(config().primaryRoute)">
            {{ config().primaryLabel }}
          </sb-primary-button>
        </sb-study-card>
      </div>
    </sb-app-shell>
  `,
})
export class FeatureWorkspaceComponent {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  protected readonly auth = inject(AuthStore);

  protected readonly config = computed(() => {
    const key = (this.route.snapshot.data['workspace'] as string) ?? 'subjects';
    return WORKSPACES[key] ?? WORKSPACES['subjects'];
  });

  protected go(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
