import { Routes } from '@angular/router';
import { authGuard, guestGuard, onboardingGuard } from './core/auth/auth.guards';

export const routes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    loadComponent: () =>
      import('./features/public/landing.component').then((m) => m.LandingComponent),
  },
  {
    path: 'features',
    loadComponent: () =>
      import('./features/public/features-page.component').then((m) => m.FeaturesPageComponent),
  },
  {
    path: 'about',
    loadComponent: () =>
      import('./features/public/about-page.component').then((m) => m.AboutPageComponent),
  },
  {
    path: 'contact',
    loadComponent: () =>
      import('./features/public/contact-page.component').then((m) => m.ContactPageComponent),
  },
  {
    path: 'login',
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/login.component').then((m) => m.LoginComponent),
  },
  {
    path: 'register',
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/register.component').then((m) => m.RegisterComponent),
  },
  {
    path: 'forgot-password',
    canActivate: [guestGuard],
    loadComponent: () =>
      import('./features/auth/forgot-password.component').then((m) => m.ForgotPasswordComponent),
  },
  {
    path: 'reset-password',
    canActivate: [guestGuard],
    loadComponent: () =>
      import('./features/auth/reset-password.component').then((m) => m.ResetPasswordComponent),
  },
  {
    path: 'onboarding',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/auth/onboarding.component').then((m) => m.OnboardingComponent),
  },
  {
    path: 'dashboard',
    canActivate: [authGuard, onboardingGuard],
    loadComponent: () =>
      import('./features/dashboard/dashboard.component').then((m) => m.DashboardComponent),
  },
  {
    path: 'subjects',
    canActivate: [authGuard, onboardingGuard],
    loadComponent: () =>
      import('./features/curriculum/subjects.component').then((m) => m.SubjectsComponent),
  },
  {
    path: 'subjects/:subjectId',
    canActivate: [authGuard, onboardingGuard],
    loadComponent: () =>
      import('./features/curriculum/subject-detail.component').then((m) => m.SubjectDetailComponent),
  },
  {
    path: 'syllabus',
    canActivate: [authGuard, onboardingGuard],
    loadComponent: () =>
      import('./features/curriculum/syllabus.component').then((m) => m.SyllabusComponent),
  },
  {
    path: 'learn/:topicId',
    canActivate: [authGuard, onboardingGuard],
    loadComponent: () =>
      import('./features/learning/learning-studio.component').then((m) => m.LearningStudioComponent),
  },
  {
    path: 'practice/:topicId',
    canActivate: [authGuard, onboardingGuard],
    loadComponent: () =>
      import('./features/learning/practice-quiz.component').then((m) => m.PracticeQuizComponent),
  },
  {
    path: 'flashcards',
    canActivate: [authGuard, onboardingGuard],
    loadComponent: () =>
      import('./features/learning/flashcards.component').then((m) => m.FlashcardsComponent),
  },
  {
    path: 'knowledge-map/:subjectId',
    canActivate: [authGuard, onboardingGuard],
    loadComponent: () =>
      import('./features/learning/knowledge-graph.component').then((m) => m.KnowledgeGraphComponent),
  },
  {
    path: 'ai-tutor',
    canActivate: [authGuard, onboardingGuard],
    loadComponent: () =>
      import('./features/tutor/ai-tutor.component').then((m) => m.AiTutorComponent),
  },
  {
    path: 'ai-examiner',
    canActivate: [authGuard, onboardingGuard],
    loadComponent: () =>
      import('./features/examination/ai-examiner.component').then((m) => m.AiExaminerComponent),
  },
  {
    path: 'pyq-analyzer',
    canActivate: [authGuard, onboardingGuard],
    loadComponent: () =>
      import('./features/examination/pyq-analyzer.component').then((m) => m.PyqAnalyzerComponent),
  },
  {
    path: 'study-planner',
    canActivate: [authGuard, onboardingGuard],
    loadComponent: () =>
      import('./features/planner/study-planner.component').then((m) => m.StudyPlannerComponent),
  },
  {
    path: 'war-room',
    canActivate: [authGuard, onboardingGuard],
    loadComponent: () =>
      import('./features/planner/war-room.component').then((m) => m.WarRoomComponent),
  },
  {
    path: 'coder-arena',
    canActivate: [authGuard, onboardingGuard],
    loadComponent: () =>
      import('./features/coder/coder-arena.component').then((m) => m.CoderArenaComponent),
  },
  {
    path: 'viva-simulator',
    canActivate: [authGuard, onboardingGuard],
    loadComponent: () =>
      import('./features/viva/viva-simulator.component').then((m) => m.VivaSimulatorComponent),
  },
  {
    path: 'peer-battle',
    canActivate: [authGuard, onboardingGuard],
    loadComponent: () =>
      import('./features/battles/peer-battle.component').then((m) => m.PeerBattleComponent),
  },
  {
    path: 'profile',
    canActivate: [authGuard, onboardingGuard],
    loadComponent: () =>
      import('./features/account/profile.component').then((m) => m.ProfileComponent),
  },
  {
    path: 'settings',
    canActivate: [authGuard, onboardingGuard],
    loadComponent: () =>
      import('./features/account/settings.component').then((m) => m.SettingsComponent),
  },
  { path: '**', redirectTo: '' },
];
