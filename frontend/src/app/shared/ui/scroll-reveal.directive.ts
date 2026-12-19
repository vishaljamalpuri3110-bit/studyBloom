import { Directive, ElementRef, OnDestroy, OnInit, inject } from '@angular/core';
import { PreferencesStore } from '../../core/preferences/preferences.store';

@Directive({
  selector: '[sbReveal]',
  standalone: true,
})
export class ScrollRevealDirective implements OnInit, OnDestroy {
  private readonly el = inject(ElementRef<HTMLElement>);
  private readonly prefs = inject(PreferencesStore);
  private observer: IntersectionObserver | null = null;

  ngOnInit(): void {
    const node = this.el.nativeElement;
    node.classList.add('sb-reveal');

    if (
      this.prefs.effectiveReducedMotion() ||
      typeof IntersectionObserver === 'undefined'
    ) {
      node.classList.add('sb-reveal-visible');
      return;
    }

    this.observer = new IntersectionObserver(
      (entries) => {
        for (const entry of entries) {
          if (entry.isIntersecting) {
            node.classList.add('sb-reveal-visible');
            this.observer?.disconnect();
          }
        }
      },
      { threshold: 0.08, rootMargin: '0px 0px -24px 0px' }
    );
    this.observer.observe(node);
  }

  ngOnDestroy(): void {
    this.observer?.disconnect();
  }
}
