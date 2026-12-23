import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { routes } from '../../app.routes';
import { AboutPageComponent } from './about-page.component';
import { ContactPageComponent } from './contact-page.component';
import { FeaturesPageComponent } from './features-page.component';
import { LandingComponent } from './landing.component';

describe('Public pages & homepage', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [
        LandingComponent,
        FeaturesPageComponent,
        AboutPageComponent,
        ContactPageComponent,
      ],
      providers: [provideRouter(routes), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
  });

  it('renders the StudyBloom homepage with required sections and local Gemini assets', () => {
    const fixture = TestBed.createComponent(LandingComponent);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    const text = el.textContent ?? '';

    expect(text).toContain('StudyBloom');
    expect(text).toContain('Turn any syllabus into a calm, personal path to exam readiness.');
    expect(text).toContain('Get Started');
    expect(text).toContain('Login');

    // All 5 StudyBloom companions
    for (const name of ['Anni', 'Manii', 'Vishu', 'Sora', 'Pip']) {
      expect(text).toContain(name);
    }

    // Core features showcase
    for (const feature of [
      'AI Tutor',
      'Learning Studio',
      'Flashcards',
      'PYQ Analyzer',
      'Adaptive Practice',
      'Study Planner',
      'Exam War-Room',
      'Peer Battle',
    ]) {
      expect(text).toContain(feature);
    }

    // How it works & FAQ
    expect(text).toContain('From scattered PDFs to calm exam confidence in four steps.');
    expect(text).toContain('Clear answers before you start.');

    // Verify all image assets are local
    const imgs = Array.from(el.querySelectorAll('img'));
    expect(imgs.length).toBeGreaterThan(0);
    for (const img of imgs) {
      const src = img.getAttribute('src') ?? '';
      expect(src.startsWith('assets/')).toBe(true);
    }
  });

  it('toggles FAQ accordion items interactively', () => {
    const fixture = TestBed.createComponent(LandingComponent);
    fixture.detectChanges();
    const comp = fixture.componentInstance;

    expect(comp.openFaqIndex()).toBe(0);
    comp.toggleFaq(2);
    expect(comp.openFaqIndex()).toBe(2);
    comp.toggleFaq(2);
    expect(comp.openFaqIndex()).toBeNull();
  });

  it('renders dedicated Features, About, and Contact pages', () => {
    const featuresFixture = TestBed.createComponent(FeaturesPageComponent);
    featuresFixture.detectChanges();
    expect(featuresFixture.nativeElement.textContent).toContain('Syllabus Decomposition');

    const aboutFixture = TestBed.createComponent(AboutPageComponent);
    aboutFixture.detectChanges();
    expect(aboutFixture.nativeElement.textContent).toContain('Deterministic mastery');

    const contactFixture = TestBed.createComponent(ContactPageComponent);
    contactFixture.detectChanges();
    expect(contactFixture.nativeElement.textContent).toContain('Reset Password');
  });
});
