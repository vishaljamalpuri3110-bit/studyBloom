import { HttpClient } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import {
  LucideAngularModule,
  Award,
  CheckCircle2,
  Clock,
  Flame,
  Pencil,
  Settings,
  Shield,
  Sparkles,
  Target,
} from 'lucide-angular';
import { firstValueFrom } from 'rxjs';
import { AuthStore } from '../../core/auth/auth.store';
import { extractApiErrorMessage } from '../../core/http/api.interceptor';
import { PreferencesStore } from '../../core/preferences/preferences.store';
import {
  AppShellComponent,
  PageHeaderComponent,
  PrimaryButtonComponent,
  SecondaryButtonComponent,
  StudyCardComponent,
  resolveCompanionAsset,
} from '../../shared/ui';
import { CurriculumService } from '../curriculum/curriculum.service';

interface EarnedBadge {
  code: string;
  name: string;
  description: string;
  xpReward: number;
}

interface LeaderboardEntry {
  rank: number;
  displayName: string;
  xp: number;
  currentStreak: number;
  isCurrentUser: boolean;
}

@Component({
  selector: 'app-profile',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    LucideAngularModule,
    AppShellComponent,
    PageHeaderComponent,
    StudyCardComponent,
    PrimaryButtonComponent,
    SecondaryButtonComponent,
  ],
  template: `
    <sb-app-shell
      pageTitle="Profile"
      [displayName]="auth.user()?.displayName || 'Student'"
      [examGoal]="auth.user()?.examGoal || ''"
      [xp]="auth.user()?.xp ?? 0"
      [streak]="auth.user()?.currentStreak ?? 0"
      (logoutRequested)="auth.logout()"
    >
      <sb-page-header
        title="Student Profile"
        subtitle="Your learning identity, daily target, badges, and progress milestones."
      >
        <div actions class="flex flex-wrap items-center gap-2">
          <sb-secondary-button size="sm" tone="neutral" (clicked)="editing.set(!editing())">
            <lucide-icon [img]="EditIcon" class="w-4 h-4" aria-hidden="true" />
            <span>{{ editing() ? 'Close Editor' : 'Edit Profile' }}</span>
          </sb-secondary-button>
          <sb-secondary-button size="sm" tone="neutral" (clicked)="go('/settings')">
            <lucide-icon [img]="SettingsIcon" class="w-4 h-4" aria-hidden="true" />
            <span>Settings</span>
          </sb-secondary-button>
          <sb-secondary-button size="sm" tone="neutral" (clicked)="auth.logout()">
            Sign out
          </sb-secondary-button>
        </div>
      </sb-page-header>

      <div class="space-y-6">
        <!-- Profile Hero Card -->
        <section
          class="rounded-2xl border p-6 sm:p-7 flex flex-col sm:flex-row sm:items-center justify-between gap-6"
          style="background-color: var(--sb-surface); border-color: var(--sb-border); box-shadow: var(--sb-shadow-sm);"
        >
          <div class="flex items-start sm:items-center gap-4 min-w-0">
            <div
              class="w-16 h-16 rounded-2xl border flex items-center justify-center shrink-0 overflow-hidden"
              style="background-color: var(--sb-lavender); border-color: var(--sb-border);"
            >
              @if (!prefs.hideCharacters() && !avatarFailed()) {
                <img
                  [src]="anniAvatarSrc"
                  alt="Anni companion avatar"
                  class="w-14 h-14 object-contain select-none"
                  (error)="avatarFailed.set(true)"
                />
              } @else {
                <span class="text-xl font-semibold" style="color: var(--sb-primary-hover);">
                  {{ initial() }}
                </span>
              }
            </div>

            <div class="min-w-0 space-y-1">
              <div class="flex flex-wrap items-center gap-2">
                <h2 class="sb-section-title m-0 truncate">{{ auth.user()?.displayName || 'Student' }}</h2>
                <span
                  class="inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-xs font-medium border"
                  [style.background-color]="auth.user()?.emailVerified ? 'var(--sb-success-bg)' : 'var(--sb-warning-bg)'"
                  [style.border-color]="auth.user()?.emailVerified ? 'var(--sb-success-border)' : 'var(--sb-warning-border)'"
                  [style.color]="auth.user()?.emailVerified ? 'var(--sb-success-text)' : 'var(--sb-warning-text)'"
                >
                  <lucide-icon [img]="VerifiedIcon" class="w-3 h-3" aria-hidden="true" />
                  <span>{{ auth.user()?.emailVerified ? 'Verified Email' : 'Verification Pending' }}</span>
                </span>
              </div>
              <p class="m-0 text-sm truncate" style="color: var(--sb-muted);">{{ auth.user()?.email }}</p>
              <p class="m-0 text-xs font-medium" style="color: var(--sb-primary);">
                Level {{ level() }} · {{ xpInCurrentLevel() }}/150 XP to Level {{ level() + 1 }}
              </p>
            </div>
          </div>

          <!-- Level Progress Bar -->
          <div class="w-full sm:w-56 shrink-0 space-y-1.5">
            <div class="flex items-center justify-between text-xs">
              <span style="color: var(--sb-muted);">Progress to next level</span>
              <span class="font-semibold">{{ levelPercent() }}%</span>
            </div>
            <div class="h-2.5 w-full rounded-full overflow-hidden" style="background-color: var(--sb-lavender);">
              <div
                class="h-full rounded-full transition-all duration-300"
                style="background-color: var(--sb-primary);"
                [style.width.%]="levelPercent()"
              ></div>
            </div>
          </div>
        </section>

        @if (savedMessage()) {
          <div
            class="rounded-xl border px-4 py-3 text-sm"
            style="background-color: var(--sb-success-bg); border-color: var(--sb-success-border); color: var(--sb-success-text);"
            role="status"
          >
            {{ savedMessage() }}
          </div>
        }
        @if (errorMessage()) {
          <div
            class="rounded-xl border px-4 py-3 text-sm"
            style="background-color: var(--sb-error-bg); border-color: var(--sb-error-border); color: var(--sb-error-text);"
            role="alert"
          >
            {{ errorMessage() }}
          </div>
        }

        <!-- Stat Cards -->
        <div class="grid grid-cols-2 lg:grid-cols-4 gap-4">
          <sb-study-card padding="sm">
            <div class="flex items-center gap-2 text-xs font-medium mb-1.5" style="color: var(--sb-muted);">
              <lucide-icon [img]="SparklesIcon" class="w-4 h-4" style="color: var(--sb-primary);" aria-hidden="true" />
              <span>Experience</span>
            </div>
            <p class="m-0 text-xl font-semibold">{{ auth.user()?.xp ?? 0 }} XP</p>
            <p class="sb-label m-0 mt-0.5 text-xs">Level {{ level() }}</p>
          </sb-study-card>

          <sb-study-card padding="sm">
            <div class="flex items-center gap-2 text-xs font-medium mb-1.5" style="color: var(--sb-muted);">
              <lucide-icon [img]="FlameIcon" class="w-4 h-4" style="color: var(--sb-coral);" aria-hidden="true" />
              <span>Study Streak</span>
            </div>
            <p class="m-0 text-xl font-semibold">{{ auth.user()?.currentStreak ?? 0 }} days</p>
            <p class="sb-label m-0 mt-0.5 text-xs flex items-center gap-1">
              <lucide-icon [img]="ShieldIcon" class="w-3 h-3" aria-hidden="true" />
              <span>{{ auth.user()?.streakShields ?? 0 }} shield(s)</span>
            </p>
          </sb-study-card>

          <sb-study-card padding="sm">
            <div class="flex items-center gap-2 text-xs font-medium mb-1.5" style="color: var(--sb-muted);">
              <lucide-icon [img]="ClockIcon" class="w-4 h-4" style="color: var(--sb-primary);" aria-hidden="true" />
              <span>Daily Target</span>
            </div>
            <p class="m-0 text-xl font-semibold">{{ auth.user()?.dailyStudyMinutes ?? 90 }} min</p>
            <p class="sb-label m-0 mt-0.5 text-xs">{{ subjectCount() }} active subject(s)</p>
          </sb-study-card>

          <sb-study-card padding="sm">
            <div class="flex items-center gap-2 text-xs font-medium mb-1.5" style="color: var(--sb-muted);">
              <lucide-icon [img]="TargetIcon" class="w-4 h-4" style="color: var(--sb-success-text);" aria-hidden="true" />
              <span>Exam Goal</span>
            </div>
            <p class="m-0 text-sm font-semibold truncate">{{ auth.user()?.examGoal || 'Not set yet' }}</p>
            <p class="sb-label m-0 mt-0.5 text-xs">{{ earnedBadges().length }} badge(s) earned</p>
          </sb-study-card>
        </div>

        @if (editing()) {
          <sb-study-card title="Edit Profile Details" subtitle="Used across your personalized study planner and greetings">
            <form [formGroup]="form" (ngSubmit)="save()" class="grid grid-cols-1 md:grid-cols-3 gap-4">
              <div>
                <label for="prof-name" class="block text-sm font-medium mb-1.5">Display name</label>
                <input
                  id="prof-name"
                  type="text"
                  formControlName="displayName"
                  class="sb-input"
                />
              </div>

              <div>
                <label for="prof-goal" class="block text-sm font-medium mb-1.5">Exam or semester goal</label>
                <input
                  id="prof-goal"
                  type="text"
                  formControlName="examGoal"
                  placeholder="e.g., B.Tech Semester 4 Finals"
                  class="sb-input"
                />
              </div>

              <div>
                <label for="prof-minutes" class="block text-sm font-medium mb-1.5">Daily study target (min)</label>
                <input
                  id="prof-minutes"
                  type="number"
                  min="15"
                  max="600"
                  formControlName="dailyStudyMinutes"
                  class="sb-input"
                />
              </div>

              <div class="md:col-span-3 flex justify-end gap-2 pt-2">
                <sb-secondary-button size="sm" tone="neutral" (clicked)="editing.set(false)">
                  Cancel
                </sb-secondary-button>
                <sb-primary-button type="submit" size="sm" [loading]="saving()">
                  Save Changes
                </sb-primary-button>
              </div>
            </form>
          </sb-study-card>
        }

        <div class="grid grid-cols-1 lg:grid-cols-2 gap-6">
          <sb-study-card title="Earned Badges" [subtitle]="earnedBadges().length + ' unlocked'">
            @if (earnedBadges().length === 0) {
              <div class="flex items-center gap-4 py-2">
                <lucide-icon [img]="AwardIcon" class="w-8 h-8 shrink-0" style="color: var(--sb-muted-subtle);" aria-hidden="true" />
                <p class="text-sm m-0" style="color: var(--sb-muted);">
                  Complete your first lesson, practice quiz, or coding exercise to unlock achievement badges.
                </p>
              </div>
            } @else {
              <div class="grid grid-cols-1 sm:grid-cols-2 gap-3">
                @for (b of earnedBadges(); track b.code) {
                  <div class="p-3.5 rounded-xl border" style="background-color: var(--sb-background); border-color: var(--sb-border);">
                    <div class="flex items-center justify-between gap-2">
                      <p class="m-0 text-sm font-semibold">{{ b.name }}</p>
                      <span class="text-xs font-medium" style="color: var(--sb-primary);">+{{ b.xpReward }} XP</span>
                    </div>
                    <p class="sb-label m-0 mt-1 text-xs">{{ b.description }}</p>
                  </div>
                }
              </div>
            }
          </sb-study-card>

          <sb-study-card variant="flat" title="Study Leaderboard" subtitle="Peer standing by XP">
            @if (leaderboard().length === 0) {
              <p class="text-sm m-0" style="color: var(--sb-muted);">No leaderboard entries yet.</p>
            } @else {
              <ul class="list-none m-0 p-0 divide-y text-sm" style="border-color: var(--sb-border);">
                @for (row of leaderboard(); track row.rank) {
                  <li class="py-2.5 flex items-center justify-between gap-3">
                    <span class="flex items-center gap-2 min-w-0">
                      <span
                        class="inline-flex h-6 w-6 items-center justify-center rounded-full text-xs font-semibold shrink-0"
                        [style.background-color]="row.isCurrentUser ? 'var(--sb-lavender)' : 'var(--sb-background)'"
                        [style.color]="row.isCurrentUser ? 'var(--sb-primary-hover)' : 'var(--sb-muted)'"
                      >
                        {{ row.rank }}
                      </span>
                      <span class="truncate font-medium">
                        {{ row.displayName }}
                        @if (row.isCurrentUser) {
                          <span class="text-xs font-semibold" style="color: var(--sb-primary);"> (You)</span>
                        }
                      </span>
                    </span>
                    <span class="text-xs font-semibold shrink-0" style="color: var(--sb-muted);">
                      {{ row.xp }} XP · {{ row.currentStreak }}d
                    </span>
                  </li>
                }
              </ul>
            }
          </sb-study-card>
        </div>
      </div>
    </sb-app-shell>
  `,
})
export class ProfileComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly curriculum = inject(CurriculumService);
  protected readonly auth = inject(AuthStore);
  protected readonly prefs = inject(PreferencesStore);

  protected readonly EditIcon = Pencil;
  protected readonly SettingsIcon = Settings;
  protected readonly VerifiedIcon = CheckCircle2;
  protected readonly SparklesIcon = Sparkles;
  protected readonly FlameIcon = Flame;
  protected readonly ShieldIcon = Shield;
  protected readonly ClockIcon = Clock;
  protected readonly TargetIcon = Target;
  protected readonly AwardIcon = Award;

  protected readonly anniAvatarSrc = resolveCompanionAsset('anni', 'welcome', 'happy', 'avatar');
  protected readonly avatarFailed = signal(false);
  protected readonly editing = signal(false);
  protected readonly saving = signal(false);
  protected readonly savedMessage = signal('');
  protected readonly errorMessage = signal('');
  protected readonly level = signal(1);
  protected readonly subjectCount = signal(0);
  protected readonly earnedBadges = signal<EarnedBadge[]>([]);
  protected readonly leaderboard = signal<LeaderboardEntry[]>([]);

  protected readonly initial = computed(() =>
    (this.auth.user()?.displayName || 'S').trim().charAt(0).toUpperCase()
  );
  protected readonly xpInCurrentLevel = computed(() => (this.auth.user()?.xp ?? 0) % 150);
  protected readonly levelPercent = computed(() =>
    Math.min(100, Math.round((this.xpInCurrentLevel() / 150) * 100))
  );

  protected readonly form = this.fb.nonNullable.group({
    displayName: ['', [Validators.required, Validators.maxLength(120)]],
    examGoal: ['', [Validators.maxLength(250)]],
    dailyStudyMinutes: [90, [Validators.required, Validators.min(15), Validators.max(600)]],
  });

  async ngOnInit(): Promise<void> {
    const u = this.auth.user();
    if (u) {
      this.form.patchValue({
        displayName: u.displayName,
        examGoal: u.examGoal ?? '',
        dailyStudyMinutes: u.dailyStudyMinutes,
      });
    }
    try {
      const [gam, board, subjs] = await Promise.all([
        firstValueFrom(this.http.get<{ level: number; earnedBadges: EarnedBadge[] }>('/api/gamification/summary')),
        firstValueFrom(this.http.get<LeaderboardEntry[]>('/api/gamification/leaderboard')),
        this.curriculum.listSubjects(),
      ]);
      this.level.set(gam.level);
      this.earnedBadges.set(gam.earnedBadges);
      this.leaderboard.set(board);
      this.subjectCount.set(subjs.length);
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    }
  }

  async save(): Promise<void> {
    this.form.markAllAsTouched();
    if (this.form.invalid) return;
    this.saving.set(true);
    this.savedMessage.set('');
    this.errorMessage.set('');
    try {
      await this.auth.updateProfile(this.form.getRawValue());
      this.savedMessage.set('Profile updated successfully.');
      this.editing.set(false);
    } catch (err) {
      this.errorMessage.set(extractApiErrorMessage(err));
    } finally {
      this.saving.set(false);
    }
  }

  protected go(path: string): void {
    void this.router.navigateByUrl(path);
  }
}
