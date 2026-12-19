import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import {
  ConfirmationDialogComponent,
  MarkdownViewComponent,
  MascotMessageComponent,
  MasteryBadgeComponent,
  SidebarComponent,
  TopicCardComponent,
} from './index';
import { FeatureFlagsService } from '../../core/features/feature-flags.service';
import { DashboardComponent } from '../../features/dashboard/dashboard.component';
import { DashboardDataService } from '../../features/dashboard/dashboard.data';
import { AuthStore } from '../../core/auth/auth.store';

describe('StudyBloom Shared UI & Dashboard', () => {
  it('renders correct mastery band labels for red, amber, and green scores', () => {
    const redFixture = TestBed.createComponent(MasteryBadgeComponent);
    redFixture.componentRef.setInput('score', 52);
    redFixture.detectChanges();
    expect(redFixture.nativeElement.textContent).toContain('Needs Focus');
    expect(redFixture.nativeElement.textContent).toContain('52%');

    const amberFixture = TestBed.createComponent(MasteryBadgeComponent);
    amberFixture.componentRef.setInput('score', 68);
    amberFixture.detectChanges();
    expect(amberFixture.nativeElement.textContent).toContain('Building');

    const greenFixture = TestBed.createComponent(MasteryBadgeComponent);
    greenFixture.componentRef.setInput('score', 85);
    greenFixture.detectChanges();
    expect(greenFixture.nativeElement.textContent).toContain('Exam Ready');
  });

  it('resolves Manii and Anni Gemini sheet asset paths and falls back cleanly on image error', () => {
    const fixture = TestBed.createComponent(MascotMessageComponent);
    fixture.componentRef.setInput('character', 'manii');
    fixture.componentRef.setInput('pose', 'explaining');
    fixture.componentRef.setInput('expression', 'warm');
    fixture.componentRef.setInput('variant', 'portrait');
    fixture.componentRef.setInput('message', 'Let us break this down step by step.');
    fixture.detectChanges();

    const img: HTMLImageElement | null = fixture.nativeElement.querySelector('img');
    expect(img).toBeTruthy();
    expect(img?.getAttribute('src')).toBe('assets/characters/learning/learning-explaining.png');

    img?.dispatchEvent(new Event('error'));
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('img')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('M');
    expect(fixture.nativeElement.textContent).toContain('Manii');
    expect(fixture.nativeElement.textContent).toContain('Let us break this down step by step.');
  });

  it('renders full non-truncated topic titles and lock reasons on TopicCardComponent', () => {
    const fixture = TestBed.createComponent(TopicCardComponent);
    fixture.componentRef.setInput('title', 'Graph Shortest Paths and Dijkstra');
    fixture.componentRef.setInput('locked', true);
    fixture.componentRef.setInput('lockReason', 'Complete Recursion first.');
    fixture.detectChanges();

    const titleEl: HTMLElement | null = fixture.nativeElement.querySelector('h3');
    expect(titleEl?.classList.contains('truncate')).toBe(false);
    expect(fixture.nativeElement.textContent).toContain('Graph Shortest Paths and Dijkstra');
    expect(fixture.nativeElement.textContent).toContain('Complete Recursion first.');
  });

  it('emits confirmed and cancelled from ConfirmationDialogComponent', () => {
    const fixture = TestBed.createComponent(ConfirmationDialogComponent);
    fixture.componentRef.setInput('open', true);
    fixture.componentRef.setInput('title', 'Delete item');
    fixture.detectChanges();

    let confirmed = false;
    let cancelled = false;
    fixture.componentInstance.confirmed.subscribe(() => (confirmed = true));
    fixture.componentInstance.cancelled.subscribe(() => (cancelled = true));

    const buttons = fixture.nativeElement.querySelectorAll('button');
    buttons[0].click();
    buttons[1].click();

    expect(cancelled).toBe(true);
    expect(confirmed).toBe(true);
  });

  it('renders unified welcome hero with single Create Subject / Upload Syllabus actions and no demo content', async () => {
    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [provideRouter([]), provideHttpClient()],
    }).compileComponents();

    const auth = TestBed.inject(AuthStore);
    auth.user.set(null);
    auth.initialized.set(true);

    const data = TestBed.inject(DashboardDataService);
    data.load = () => {
      data.loading.set(false);
      data.summary.set(null);
    };

    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    const text = el.textContent ?? '';
    expect(text).toContain('Welcome to StudyBloom');
    expect(text).toContain('Anni');

    const createMatches = text.match(/Create Subject/g) ?? [];
    const uploadMatches = text.match(/Upload Syllabus/g) ?? [];
    expect(createMatches.length).toBe(1);
    expect(uploadMatches.length).toBe(1);

    expect(text).not.toContain('StudyBloom UI Foundation');
    expect(text).not.toContain('Design System Foundation');
    expect(text).not.toContain('Open Dialog');
  });

  it('toggles collapsible sidebar and hides optional experimental links by default', async () => {
    await TestBed.configureTestingModule({
      imports: [SidebarComponent],
      providers: [provideRouter([])],
    }).compileComponents();

    const flags = TestBed.inject(FeatureFlagsService);
    flags.setSidebarCollapsed(false);
    flags.setExperimentalEnabled(false);

    const fixture = TestBed.createComponent(SidebarComponent);
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent ?? '';
    expect(text).toContain('Dashboard');
    expect(text).toContain('Learning');
    expect(text).toContain('Exam Preparation');
    expect(text).toContain('Productivity');
    expect(text).toContain('Account');
    expect(text).not.toContain('Peer Battle');
    expect(text).not.toContain('Viva Simulator');

    flags.toggleSidebar();
    fixture.detectChanges();
    const aside = fixture.nativeElement.querySelector('aside') as HTMLElement;
    expect(aside.classList.contains('sb-sidebar-collapsed')).toBe(true);

    flags.setExperimentalEnabled(true);
    flags.setSidebarCollapsed(false);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Peer Battle');
    expect(fixture.nativeElement.textContent).toContain('Viva Simulator');
  });

  it('renders clean Markdown headings and strips raw script tags safely', () => {
    const fixture = TestBed.createComponent(MarkdownViewComponent);
    fixture.componentRef.setInput(
      'content',
      '## Key Idea\n\n- **Memoization** caches results\n\n<script>alert(1)</script>'
    );
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('h2')?.textContent).toContain('Key Idea');
    expect(el.querySelector('li strong')?.textContent).toContain('Memoization');
    expect(el.querySelector('script')).toBeNull();
  });
});
