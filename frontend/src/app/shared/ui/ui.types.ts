export type CompanionCharacter =
  | 'pip'
  | 'anni'
  | 'manii'
  | 'vishu'
  | 'sora'
  | 'hana'
  | 'mira'
  | 'ren';

export type CompanionPose =
  | 'welcome'
  | 'studying'
  | 'thinking'
  | 'explaining'
  | 'celebrating'
  | 'encouraging'
  | 'focused'
  | 'confused'
  | 'sleepy';

export type CompanionExpression =
  | 'happy'
  | 'warm'
  | 'curious'
  | 'sparkle'
  | 'gentle'
  | 'determined'
  | 'question'
  | 'resting';

export type CompanionDisplayVariant = 'avatar' | 'portrait';

export interface NavItem {
  label: string;
  route: string;
  icon: string;
  section: 'dashboard' | 'learning' | 'exam' | 'productivity' | 'account' | 'experimental';
  badge?: string;
}

export interface CompanionMeta {
  name: string;
  role: string;
  accentBg: string;
  accentText: string;
  initials: string;
}

export const BRAND_LOGO_LIGHT = 'assets/brand/studybloom-logo/pip-logo-light.png';
export const BRAND_LOGO_DARK = 'assets/brand/studybloom-logo/pip-logo-dark.png';

const ANNI_META: CompanionMeta = {
  name: 'Anni',
  role: 'Study Companion',
  accentBg: 'var(--sb-lavender)',
  accentText: 'var(--sb-primary)',
  initials: 'A',
};

const MANII_META: CompanionMeta = {
  name: 'Manii',
  role: 'Learning Guide',
  accentBg: 'var(--sb-mint)',
  accentText: 'var(--sb-success-text)',
  initials: 'M',
};

const VISHU_META: CompanionMeta = {
  name: 'Vishu',
  role: 'Quiz & Challenge',
  accentBg: 'var(--sb-coral-soft)',
  accentText: 'var(--sb-error-text)',
  initials: 'V',
};

export const COMPANION_META: Record<CompanionCharacter, CompanionMeta> = {
  pip: {
    name: 'Pip',
    role: 'StudyBloom Mascot',
    accentBg: 'var(--sb-lavender)',
    accentText: 'var(--sb-primary)',
    initials: 'P',
  },
  anni: ANNI_META,
  hana: ANNI_META,
  manii: MANII_META,
  mira: MANII_META,
  vishu: VISHU_META,
  ren: VISHU_META,
  sora: {
    name: 'Sora',
    role: 'Coding Companion',
    accentBg: 'var(--sb-lavender)',
    accentText: 'var(--sb-info-text)',
    initials: 'S',
  },
};

export function resolveCompanionAsset(
  character: CompanionCharacter,
  pose: CompanionPose,
  expression: CompanionExpression,
  variant: CompanionDisplayVariant = 'avatar'
): string {
  if (pose === 'confused' || expression === 'question') {
    return 'assets/characters/expressions/chibi-confused.png';
  }

  switch (character) {
    case 'anni':
    case 'hana':
      if (pose === 'celebrating' || expression === 'sparkle') {
        return 'assets/characters/welcome/chibi-sparkle.png';
      }
      if (pose === 'encouraging' || expression === 'gentle') {
        return variant === 'portrait'
          ? 'assets/characters/welcome/welcome-waving.png'
          : 'assets/characters/welcome/chibi-smile.png';
      }
      return variant === 'portrait'
        ? 'assets/characters/welcome/welcome-waving.png'
        : 'assets/characters/welcome/welcome-happy.png';

    case 'manii':
    case 'mira':
      if (pose === 'thinking' || expression === 'curious') {
        return 'assets/characters/learning/chibi-thinking.png';
      }
      return variant === 'portrait' || pose === 'explaining'
        ? 'assets/characters/learning/learning-explaining.png'
        : 'assets/characters/learning/learning-calm.png';

    case 'vishu':
    case 'ren':
      return variant === 'portrait' || pose === 'focused' || pose === 'celebrating'
        ? 'assets/characters/quiz/quiz-cheering.png'
        : 'assets/characters/quiz/quiz-wink.png';

    case 'sora':
      return variant === 'portrait' || pose === 'studying'
        ? 'assets/characters/coding/coding-laptop.png'
        : 'assets/characters/coding/coding-calm.png';

    case 'pip':
    default:
      if (pose === 'sleepy' || expression === 'resting') {
        return 'assets/characters/expressions/pip-sleepy.png';
      }
      return 'assets/characters/expressions/pip-happy.png';
  }
}
