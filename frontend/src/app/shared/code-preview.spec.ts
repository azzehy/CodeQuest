import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { CodePreview } from './code-preview';

@Component({
  imports: [CodePreview],
  template: `<app-code-preview [code]="code" [language]="language" />`,
})
class Host {
  code = 'print("hi")';
  language = 'python';
}

describe('CodePreview', () => {
  it('highlights known languages', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const html = (fixture.nativeElement as HTMLElement).querySelector('code')!.innerHTML;
    expect(html).toContain('hljs-');
  });

  it('escapes markup instead of rendering it for unknown languages', async () => {
    const fixture = TestBed.createComponent(Host);
    fixture.componentInstance.code = '<img src=x onerror=alert(1)>';
    fixture.componentInstance.language = 'brainfuck';
    await fixture.whenStable();
    fixture.changeDetectorRef.detectChanges();
    const el = (fixture.nativeElement as HTMLElement).querySelector('code')!;
    expect(el.querySelector('img')).toBeNull();
    expect(el.textContent).toContain('<img src=x onerror=alert(1)>');
  });

  it('escapes markup inside highlighted code too', async () => {
    const fixture = TestBed.createComponent(Host);
    fixture.componentInstance.code = 'print("<script>alert(1)</script>")';
    await fixture.whenStable();
    fixture.changeDetectorRef.detectChanges();
    expect((fixture.nativeElement as HTMLElement).querySelector('script')).toBeNull();
  });
});
