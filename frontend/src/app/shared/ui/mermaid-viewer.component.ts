import { Component, ElementRef, ViewChild, effect, input, signal } from '@angular/core';
import mermaid from 'mermaid';

let mermaidInitialized = false;

@Component({
  selector: 'sb-mermaid-viewer',
  standalone: true,
  template: `
    <div class="rounded-xl border p-4" style="background-color: var(--sb-background); border-color: var(--sb-border);">
      <div [hidden]="!renderFailed()" class="text-sm space-y-2" style="color: var(--sb-muted);">
        <p class="m-0 font-medium" style="color: var(--sb-text);">Diagram syntax fallback</p>
        @if (fallbackText()) {
          <p class="m-0">{{ fallbackText() }}</p>
        }
        <pre class="m-0 p-3 rounded-lg text-xs overflow-x-auto" style="background-color: var(--sb-surface); border: 1px solid var(--sb-border);">{{ syntax() }}</pre>
      </div>
      <div #diagramHost [hidden]="renderFailed()" class="overflow-x-auto flex justify-center"></div>
    </div>
  `,
})
export class MermaidViewerComponent {
  readonly syntax = input.required<string>();
  readonly fallbackText = input('');

  @ViewChild('diagramHost') private host?: ElementRef<HTMLDivElement>;
  protected readonly renderFailed = signal(false);

  constructor() {
    if (!mermaidInitialized) {
      mermaid.initialize({
        startOnLoad: false,
        securityLevel: 'strict',
        theme: 'neutral',
        fontFamily: 'Inter, -apple-system, BlinkMacSystemFont, Segoe UI, sans-serif',
      });
      mermaidInitialized = true;
    }

    effect(() => {
      const code = this.syntax()?.trim();
      if (!code) {
        this.renderFailed.set(true);
        return;
      }
      queueMicrotask(() => void this.renderDiagram(code));
    });
  }

  private async renderDiagram(code: string): Promise<void> {
    if (!this.host?.nativeElement) return;
    const id = 'sb-mmd-' + Math.random().toString(36).slice(2, 10);
    try {
      this.renderFailed.set(false);
      const { svg } = await mermaid.render(id, code);
      this.host.nativeElement.innerHTML = svg;
    } catch {
      this.host.nativeElement.innerHTML = '';
      // Clean up any detached error SVG Mermaid leaves in document.body
      const orphan = typeof document !== 'undefined' ? document.getElementById('d' + id) : null;
      orphan?.remove();
      this.renderFailed.set(true);
    }
  }
}
