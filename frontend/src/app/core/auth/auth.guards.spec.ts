import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { authGuard, guestGuard, onboardingGuard } from './auth.guards';
import { AuthStore, AuthUser } from './auth.store';

function sampleUser(onboardingCompleted: boolean): AuthUser {
  return {
    id: '11111111-1111-1111-1111-111111111111',
    email: 'anni@studybloom.app',
    emailVerified: true,
    displayName: 'Anni',
    examGoal: 'GATE CS',
    dailyStudyMinutes: 90,
    preferredTone: 'FRIENDLY',
    reducedMotion: false,
    hideCharacters: false,
    onboardingCompleted,
    xp: 20,
    currentStreak: 2,
    streakShields: 1,
  };
}

describe('Auth Route Guards', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient()],
    });
  });

  it('redirects unauthenticated users from authGuard to /login', async () => {
    const auth = TestBed.inject(AuthStore);
    auth.user.set(null);
    auth.initialized.set(true);

    const result = await TestBed.runInInjectionContext(() =>
      authGuard({} as ActivatedRouteSnapshot, { url: '/dashboard' } as RouterStateSnapshot)
    );

    const router = TestBed.inject(Router);
    expect(result instanceof UrlTree).toBe(true);
    expect(router.serializeUrl(result as UrlTree)).toBe('/login?redirect=%2Fdashboard');
  });

  it('redirects authenticated users without onboarding from onboardingGuard to /onboarding', async () => {
    const auth = TestBed.inject(AuthStore);
    auth.user.set(sampleUser(false));
    auth.initialized.set(true);

    const result = await TestBed.runInInjectionContext(() =>
      onboardingGuard({} as ActivatedRouteSnapshot, { url: '/dashboard' } as RouterStateSnapshot)
    );

    const router = TestBed.inject(Router);
    expect(result instanceof UrlTree).toBe(true);
    expect(router.serializeUrl(result as UrlTree)).toBe('/onboarding');
  });

  it('redirects onboarded users away from guestGuard to /dashboard', async () => {
    const auth = TestBed.inject(AuthStore);
    auth.user.set(sampleUser(true));
    auth.initialized.set(true);

    const result = await TestBed.runInInjectionContext(() =>
      guestGuard({} as ActivatedRouteSnapshot, { url: '/login' } as RouterStateSnapshot)
    );

    const router = TestBed.inject(Router);
    expect(result instanceof UrlTree).toBe(true);
    expect(router.serializeUrl(result as UrlTree)).toBe('/dashboard');
  });
});
