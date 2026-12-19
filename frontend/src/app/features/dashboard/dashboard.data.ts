import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { catchError, of } from 'rxjs';
import { AuthStore } from '../../core/auth/auth.store';

export interface DashboardExamSummary {
  subjectId: string;
  subjectName: string;
  examDate: string;
  daysRemaining: number;
  isWarRoomActive: boolean;
}

export interface DashboardStudyTask {
  id: string;
  topicId: string;
  topicTitle: string;
  subjectName: string;
  plannedMinutes: number;
  completed: boolean;
}

export interface DashboardSubjectProgress {
  subjectId: string;
  name: string;
  readinessScore: number;
  topicsCompleted: number;
  totalTopics: number;
}

export interface DashboardTopicMastery {
  topicId: string;
  title: string;
  unitLabel: string;
  estimatedMinutes: number;
  masteryScore: number;
  locked: boolean;
  lockReason?: string;
  completed: boolean;
}

export interface DashboardActivityItem {
  id: string;
  label: string;
  subjectName: string;
  occurredAt: string;
}

export interface DashboardSummary {
  upcomingExams: DashboardExamSummary[];
  todaysPlan: DashboardStudyTask[];
  subjects: DashboardSubjectProgress[];
  topics: DashboardTopicMastery[];
  continueLearning: DashboardTopicMastery | null;
  dueFlashcardsCount: number;
  recentActivity: DashboardActivityItem[];
}

@Injectable({ providedIn: 'root' })
export class DashboardDataService {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthStore);

  readonly loading = signal(false);
  readonly summary = signal<DashboardSummary | null>(null);
  readonly user = this.auth.user;
  readonly authenticated = this.auth.isAuthenticated;

  load(): void {
    this.loading.set(true);
    this.http
      .get<DashboardSummary>('/api/dashboard')
      .pipe(catchError(() => of(null)))
      .subscribe({
        next: (summary) => {
          this.summary.set(summary);
          this.loading.set(false);
        },
        error: () => {
          this.loading.set(false);
        },
      });
  }
}
