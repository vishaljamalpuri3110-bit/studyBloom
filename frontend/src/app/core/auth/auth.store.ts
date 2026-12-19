import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, firstValueFrom, of, switchMap } from 'rxjs';
import { PreferencesStore } from '../preferences/preferences.store';

export interface AuthUser {
  id: string;
  email: string;
  emailVerified: boolean;
  displayName: string;
  examGoal: string | null;
  dailyStudyMinutes: number;
  preferredTone: 'FRIENDLY' | 'QUIET' | 'PLAYFUL';
  reducedMotion: boolean;
  hideCharacters: boolean;
  onboardingCompleted: boolean;
  xp: number;
  currentStreak: number;
  streakShields: number;
}

@Injectable({ providedIn: 'root' })
export class AuthStore {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly prefs = inject(PreferencesStore);

  private initPromise: Promise<void> | null = null;

  readonly user = signal<AuthUser | null>(null);
  readonly initialized = signal(false);
  readonly busy = signal(false);

  readonly isAuthenticated = computed(() => this.user() !== null);
  readonly onboardingCompleted = computed(() => this.user()?.onboardingCompleted ?? false);

  async ensureInitialized(): Promise<void> {
    if (this.initialized()) {
      return;
    }
    if (!this.initPromise) {
      this.initPromise = this.restoreSession().finally(() => {
        this.initialized.set(true);
      });
    }
    return this.initPromise;
  }

  async restoreSession(): Promise<void> {
    await firstValueFrom(this.http.get('/api/auth/csrf').pipe(catchError(() => of(null))));
    const me = await firstValueFrom(
      this.http.get<AuthUser>('/api/auth/me').pipe(catchError(() => of(null)))
    );
    this.setUser(me);
  }

  async ensureCsrfCookie(): Promise<void> {
    await firstValueFrom(this.http.get('/api/auth/csrf').pipe(catchError(() => of(null))));
  }

  async login(email: string, password: string): Promise<AuthUser> {
    this.busy.set(true);
    try {
      await this.ensureCsrfCookie();
      const user = await firstValueFrom(
        this.http.post<AuthUser>('/api/auth/login', { email, password })
      );
      this.setUser(user);
      return user;
    } finally {
      this.busy.set(false);
    }
  }

  async register(email: string, password: string, displayName: string): Promise<AuthUser> {
    this.busy.set(true);
    try {
      await this.ensureCsrfCookie();
      const user = await firstValueFrom(
        this.http.post<AuthUser>('/api/auth/register', { email, password, displayName })
      );
      this.setUser(user);
      return user;
    } finally {
      this.busy.set(false);
    }
  }

  async verifyEmail(token: string): Promise<{ message: string }> {
    await this.ensureCsrfCookie();
    const res = await firstValueFrom(
      this.http.post<{ message: string }>('/api/auth/verify-email', { token })
    );
    if (this.user()) {
      await this.restoreSession();
    }
    return res;
  }

  async forgotPassword(email: string): Promise<{ message: string }> {
    await this.ensureCsrfCookie();
    return firstValueFrom(
      this.http.post<{ message: string }>('/api/auth/forgot-password', { email })
    );
  }

  async resetPassword(token: string, newPassword: string): Promise<{ message: string }> {
    await this.ensureCsrfCookie();
    return firstValueFrom(
      this.http.post<{ message: string }>('/api/auth/reset-password', { token, newPassword })
    );
  }

  async completeOnboarding(payload: {
    displayName: string;
    examGoal: string;
    dailyStudyMinutes: number;
    preferredTone: 'FRIENDLY' | 'QUIET' | 'PLAYFUL';
  }): Promise<AuthUser> {
    await this.ensureCsrfCookie();
    const updated = await firstValueFrom(
      this.http.post<AuthUser>('/api/student/onboarding', payload)
    );
    this.setUser(updated);
    return updated;
  }

  async updateProfile(payload: {
    displayName: string;
    examGoal: string;
    dailyStudyMinutes: number;
  }): Promise<AuthUser> {
    await this.ensureCsrfCookie();
    const updated = await firstValueFrom(
      this.http.put<AuthUser>('/api/student/profile', payload)
    );
    this.setUser(updated);
    return updated;
  }

  async updatePreferences(payload: {
    preferredTone: 'FRIENDLY' | 'QUIET' | 'PLAYFUL';
    reducedMotion: boolean;
    hideCharacters: boolean;
  }): Promise<AuthUser> {
    await this.ensureCsrfCookie();
    const updated = await firstValueFrom(
      this.http.put<AuthUser>('/api/student/preferences', payload)
    );
    this.setUser(updated);
    return updated;
  }

  async logout(): Promise<void> {
    await this.ensureCsrfCookie();
    await firstValueFrom(
      this.http.post('/api/auth/logout', {}).pipe(catchError(() => of(null)))
    );
    this.setUser(null);
    this.initPromise = null;
    await this.router.navigateByUrl('/login');
  }

  async deleteAccount(): Promise<void> {
    await this.ensureCsrfCookie();
    await firstValueFrom(
      this.http.delete('/api/student/account').pipe(
        switchMap(() => of(null))
      )
    );
    this.setUser(null);
    this.initPromise = null;
    await this.router.navigateByUrl('/login');
  }

  googleLoginUrl(): string {
    return '/oauth2/authorization/google';
  }

  private setUser(user: AuthUser | null): void {
    this.user.set(user);
    this.initialized.set(true);
    if (user) {
      this.prefs.applyFromUser(user);
    }
  }
}
