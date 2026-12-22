import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { ChallengeDetail } from './challenge.api';
import { ChallengeForm } from './challenge-form';

const detail = (status: ChallengeDetail['status']): ChallengeDetail => ({
  id: 'c1',
  title: 'Git log',
  category: 'git',
  difficulty: 'EASY',
  type: 'MULTIPLE_CHOICE',
  status,
  authorId: 'a',
  reviewerId: null,
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
  publishedAt: null,
  content: { question: 'Which?', options: ['a', 'b', 'c'], correctIndex: 2, explanation: 'Because c.' },
});

describe('ChallengeForm', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [ChallengeForm],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
  });

  async function open(id: string | undefined, status?: ChallengeDetail['status']) {
    const fixture = TestBed.createComponent(ChallengeForm);
    if (id) fixture.componentRef.setInput('id', id);
    await fixture.whenStable();
    if (id) {
      http.expectOne(`/api/admin/challenges/${id}`).flush(detail(status!));
      await fixture.whenStable();
    }
    fixture.detectChanges();
    return fixture;
  }

  const text = (f: { nativeElement: unknown }) => (f.nativeElement as HTMLElement).textContent ?? '';
  const buttons = (f: { nativeElement: unknown }) =>
    Array.from((f.nativeElement as HTMLElement).querySelectorAll('button')).map((b) => b.textContent?.trim());

  it('loads an existing challenge into the form', async () => {
    const fixture = await open('c1', 'DRAFT');
    const input = (fixture.nativeElement as HTMLElement).querySelector('input') as HTMLInputElement;
    expect(input.value).toBe('Git log');
    expect(text(fixture)).toContain('DRAFT');
  });

  it('offers review and delete on drafts, publish on reviewed, retire on published', async () => {
    expect(buttons(await open('c1', 'DRAFT'))).toEqual(
      expect.arrayContaining(['Mark as reviewed', 'Delete draft', 'Save changes']),
    );
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      imports: [ChallengeForm],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
    expect(buttons(await open('c1', 'REVIEWED'))).toEqual(
      expect.arrayContaining(['Publish', 'Send back to draft']),
    );
  });

  it('is read-only once published', async () => {
    const fixture = await open('c1', 'PUBLISHED');
    expect(buttons(fixture)).not.toContain('Save changes');
    expect(buttons(fixture)).toContain('Retire');
    expect(((fixture.nativeElement as HTMLElement).querySelector('input') as HTMLInputElement).disabled).toBe(true);
  });

  it('sends the typed content when creating and shows server-side problems', async () => {
    const fixture = await open(undefined);
    const form = (fixture.componentInstance as unknown as { form: ChallengeForm['form' & keyof ChallengeForm] }).form as any;
    form.patchValue({ title: 'T', category: 'git', question: 'Q?', explanation: 'E' });
    form.controls.options.at(0).setValue('yes');
    form.controls.options.at(1).setValue('no');
    form.controls.correctIndex.setValue(1);

    (fixture.componentInstance as unknown as { save(): void }).save();
    const req = http.expectOne('/api/admin/challenges');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      title: 'T',
      category: 'git',
      difficulty: 'EASY',
      type: 'MULTIPLE_CHOICE',
      content: { question: 'Q?', options: ['yes', 'no'], correctIndex: 1, explanation: 'E' },
    });
    req.flush(
      { detail: 'Invalid challenge content', problems: ["'explanation' is required"] },
      { status: 400, statusText: 'Bad Request' },
    );
    fixture.detectChanges();
    expect(text(fixture)).toContain("'explanation' is required");
  });

  it('does not submit an invalid form', async () => {
    const fixture = await open(undefined);
    (fixture.componentInstance as unknown as { save(): void }).save();
    http.expectNone('/api/admin/challenges');
  });
});
