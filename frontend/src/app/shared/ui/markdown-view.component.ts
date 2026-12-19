import { Component, SecurityContext, computed, inject, input } from '@angular/core';
import { DomSanitizer, SafeHtml } from '@angular/platform-browser';

@Component({
  selector: 'sb-markdown-view',
  standalone: true,
  template: `<div class="sb-markdown" [innerHTML]="renderedHtml()"></div>`,
  styles: [`
    .sb-markdown {
      font-size: 0.915rem;
      line-height: 1.65;
      color: var(--sb-text);
      word-break: break-word;
    }
    .sb-markdown :first-child { margin-top: 0; }
    .sb-markdown :last-child { margin-bottom: 0; }
    .sb-markdown h2 {
      font-size: 1.1rem;
      font-weight: 600;
      margin: 1.1rem 0 0.5rem;
      color: var(--sb-text);
    }
    .sb-markdown h3, .sb-markdown h4 {
      font-size: 0.975rem;
      font-weight: 600;
      margin: 0.95rem 0 0.4rem;
      color: var(--sb-text);
    }
    .sb-markdown p {
      margin: 0.5rem 0;
    }
    .sb-markdown ul, .sb-markdown ol {
      margin: 0.5rem 0 0.75rem;
      padding-left: 1.35rem;
    }
    .sb-markdown li {
      margin: 0.25rem 0;
    }
    .sb-markdown pre {
      margin: 0.75rem 0;
      padding: 0.85rem 1rem;
      border-radius: 12px;
      background-color: var(--sb-background);
      border: 1px solid var(--sb-border);
      overflow-x: auto;
      font-family: var(--sb-font-mono);
      font-size: 0.8rem;
      line-height: 1.5;
    }
    .sb-markdown code {
      font-family: var(--sb-font-mono);
      font-size: 0.84em;
      background-color: var(--sb-lavender);
      color: var(--sb-primary-hover);
      padding: 0.1rem 0.35rem;
      border-radius: 6px;
    }
    .sb-markdown pre code {
      background: transparent;
      color: var(--sb-text);
      padding: 0;
    }
    .sb-markdown strong {
      font-weight: 600;
      color: var(--sb-text);
    }
    .sb-markdown blockquote {
      margin: 0.65rem 0;
      padding: 0.5rem 0.85rem;
      border-left: 3px solid var(--sb-primary);
      background-color: var(--sb-background);
      border-radius: 0 10px 10px 0;
      color: var(--sb-muted);
    }
  `],
})
export class MarkdownViewComponent {
  private readonly sanitizer = inject(DomSanitizer);
  readonly content = input<string>('');

  protected readonly renderedHtml = computed<SafeHtml>(() => {
    const raw = this.content() ?? '';
    const html = this.toSafeMarkdownHtml(raw);
    return this.sanitizer.bypassSecurityTrustHtml(
      this.sanitizer.sanitize(SecurityContext.HTML, html) ?? ''
    );
  });

  private toSafeMarkdownHtml(markdown: string): string {
    if (!markdown.trim()) return '';

    const normalized = markdown.replace(/\r\n/g, '\n');
    const codeBlocks: string[] = [];
    const withPlaceholders = normalized.replace(/```([a-zA-Z0-9_-]*)\n([\s\S]*?)```/g, (_, _lang, code) => {
      const idx = codeBlocks.length;
      codeBlocks.push(`<pre><code>${this.escapeHtml(code.trimEnd())}</code></pre>`);
      return `\n@@SB_CODE_${idx}@@\n`;
    });

    const lines = withPlaceholders.split('\n');
    const out: string[] = [];
    let inUl = false;
    let inOl = false;

    const closeLists = () => {
      if (inUl) {
        out.push('</ul>');
        inUl = false;
      }
      if (inOl) {
        out.push('</ol>');
        inOl = false;
      }
    };

    for (const rawLine of lines) {
      const trimmed = rawLine.trim();
      if (!trimmed) {
        closeLists();
        continue;
      }

      const codeMatch = trimmed.match(/^@@SB_CODE_(\d+)@@$/);
      if (codeMatch) {
        closeLists();
        out.push(codeBlocks[Number(codeMatch[1])] ?? '');
        continue;
      }

      if (/^#{1,2}\s+/.test(trimmed)) {
        closeLists();
        out.push(`<h2>${this.formatInline(trimmed.replace(/^#{1,2}\s+/, ''))}</h2>`);
        continue;
      }
      if (/^###\s+/.test(trimmed)) {
        closeLists();
        out.push(`<h3>${this.formatInline(trimmed.replace(/^###\s+/, ''))}</h3>`);
        continue;
      }
      if (/^####\s+/.test(trimmed)) {
        closeLists();
        out.push(`<h4>${this.formatInline(trimmed.replace(/^####\s+/, ''))}</h4>`);
        continue;
      }
      if (/^>\s+/.test(trimmed)) {
        closeLists();
        out.push(`<blockquote>${this.formatInline(trimmed.replace(/^>\s+/, ''))}</blockquote>`);
        continue;
      }
      if (/^[-*•]\s+/.test(trimmed)) {
        if (inOl) {
          out.push('</ol>');
          inOl = false;
        }
        if (!inUl) {
          out.push('<ul>');
          inUl = true;
        }
        out.push(`<li>${this.formatInline(trimmed.replace(/^[-*•]\s+/, ''))}</li>`);
        continue;
      }
      if (/^\d+[.)]\s+/.test(trimmed)) {
        if (inUl) {
          out.push('</ul>');
          inUl = false;
        }
        if (!inOl) {
          out.push('<ol>');
          inOl = true;
        }
        out.push(`<li>${this.formatInline(trimmed.replace(/^\d+[.)]\s+/, ''))}</li>`);
        continue;
      }

      closeLists();
      out.push(`<p>${this.formatInline(trimmed)}</p>`);
    }
    closeLists();
    return out.join('\n');
  }

  private formatInline(text: string): string {
    let escaped = this.escapeHtml(text);
    // Inline code
    escaped = escaped.replace(/`([^`]+)`/g, '<code>$1</code>');
    // Bold
    escaped = escaped.replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>');
    // Italic
    escaped = escaped.replace(/(^|\s)\*([^*]+)\*(?=\s|[.,;:!?]|$)/g, '$1<em>$2</em>');
    // Clean math delimiters into readable formatted inline code if LaTeX $$ / $
    escaped = escaped.replace(/\$([^$]+)\$/g, '<code>$1</code>');
    return escaped;
  }

  private escapeHtml(raw: string): string {
    return raw
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }
}
