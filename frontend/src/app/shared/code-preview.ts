import { Component, computed, input } from '@angular/core';
import hljs from 'highlight.js/lib/core';
import bash from 'highlight.js/lib/languages/bash';
import java from 'highlight.js/lib/languages/java';
import javascript from 'highlight.js/lib/languages/javascript';
import python from 'highlight.js/lib/languages/python';
import sql from 'highlight.js/lib/languages/sql';
import typescript from 'highlight.js/lib/languages/typescript';

hljs.registerLanguage('bash', bash);
hljs.registerLanguage('java', java);
hljs.registerLanguage('javascript', javascript);
hljs.registerLanguage('python', python);
hljs.registerLanguage('sql', sql);
hljs.registerLanguage('typescript', typescript);

const ALIASES: Record<string, string> = { js: 'javascript', ts: 'typescript', sh: 'bash', shell: 'bash', py: 'python' };

/** Syntax-highlighted, read-only code block. Output of highlight.js is HTML-escaped, then sanitised by Angular. */
@Component({
  selector: 'app-code-preview',
  template: `<pre><code class="hljs" [innerHTML]="html()"></code></pre>`,
  styles: `
    pre { margin: 0; overflow-x: auto; border: 2px solid var(--line); background: #0d1117; }
    code { display: block; padding: 0.75rem; font-size: 0.9rem; }
  `,
})
export class CodePreview {
  readonly code = input.required<string>();
  readonly language = input<string>('');

  protected readonly html = computed(() => {
    const lang = this.language().trim().toLowerCase();
    const name = ALIASES[lang] ?? lang;
    const source = this.code();
    return name && hljs.getLanguage(name)
      ? hljs.highlight(source, { language: name, ignoreIllegals: true }).value
      : escapeHtml(source);
  });
}

function escapeHtml(text: string): string {
  return text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
}
