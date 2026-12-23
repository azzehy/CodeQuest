import { TestBed, ComponentFixture } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { DailyView } from './daily.api';
import { Play } from './play';

const base: DailyView = {
  date: '2026-12-22',
  state: 'NOT_STARTED',
  category: 'git',
  difficulty: 'EASY',
  type: 'MULTIPLE_CHOICE',
  timeLimitSeconds: 90,
  secondsRemaining: null,
  title: null,
  challenge: null,
  result: null,
};

const mcInProgress: DailyView = {
  ...base,
  state: 'IN_PROGRESS',
  secondsRemaining: 90,
  title: 'Git: compact history',
  challenge: { question: 'Which command?', options: ['git a', 'git b', 'git c'] },
};

const mcDone = (correct: boolean, submitted: string): DailyView => ({
  ...mcInProgress,
  state: 'COMPLETED',
  secondsRemaining: null,
  result: {
    correct,
    timedOut: false,
    points: 0,
    submittedAnswer: submitted,
    correctAnswer: '1',
    explanation: 'Because b.',
  },
});

describe('Play', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<Play>;

  const el = () => fixture.nativeElement as HTMLElement;
  const text = () => el().textContent ?? '';
  const button = (label: string) =>
    Array.from(el().querySelectorAll('button')).find((b) => b.textContent?.includes(label)) as HTMLButtonElement;

  function open(initial: DailyView) {
    fixture = TestBed.createComponent(Play);
    fixture.detectChanges();
    http.expectOne('/api/daily').flush(initial);
    fixture.detectChanges();
  }

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [Play],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    fixture?.destroy();
    vi.useRealTimers();
  });

  it('shows only metadata before the player starts', () => {
    open(base);
    expect(text()).toContain('git');
    expect(text()).toContain('90 seconds');
    expect(button('Start')).toBeTruthy();
    expect(text()).not.toContain('Which command?');
  });

  it('starts the attempt and shows the question with the server-provided time', () => {
    open(base);
    button('Start').click();
    http.expectOne('/api/daily/start').flush(mcInProgress);
    fixture.detectChanges();
    expect(text()).toContain('Which command?');
    expect(text()).toContain('90s');
    expect(el().querySelectorAll('input[type=radio]').length).toBe(3);
  });

  it('cannot submit until an option is chosen, then sends its index', () => {
    open(mcInProgress);
    expect(button('Submit').disabled).toBe(true);

    (el().querySelectorAll('input[type=radio]')[1] as HTMLInputElement).click();
    fixture.detectChanges();
    expect(button('Submit').disabled).toBe(false);

    button('Submit').click();
    const req = http.expectOne('/api/daily/answer');
    expect(req.request.body).toEqual({ answer: '1' });
    req.flush(mcDone(true, '1'));
    fixture.detectChanges();
    expect(text()).toContain('Correct!');
    expect(text()).toContain('Because b.');
  });

  it('shows the player their wrong answer and the right one as option text', () => {
    open(mcDone(false, '0'));
    expect(text()).toContain('Not quite');
    expect(text()).toContain('git a');
    expect(text()).toContain('git b');
  });

  it('submits typed output for code challenges', () => {
    open({
      ...base,
      type: 'CODE_OUTPUT',
      state: 'IN_PROGRESS',
      secondsRemaining: 60,
      title: 'Python: alias',
      challenge: { language: 'python', languageVersion: 'Python 3.11', snippet: 'print(1)' },
    });
    expect(button('Submit').disabled).toBe(true);
    const area = el().querySelector('textarea') as HTMLTextAreaElement;
    area.value = '1';
    area.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    button('Submit').click();
    const req = http.expectOne('/api/daily/answer');
    expect(req.request.body).toEqual({ answer: '1' });
    req.flush({ ...base, state: 'COMPLETED', result: { correct: true, timedOut: false, points: 0, submittedAnswer: '1', correctAnswer: '1', explanation: 'ok' } });
  });

  it('shows the XP earned on the result screen', () => {
    open({ ...mcDone(true, '1'), result: { ...mcDone(true, '1').result!, points: 150 } });
    expect(text()).toContain('+150 XP');
    expect(text()).toContain('See your progress');
  });

  it('says no XP was earned for a wrong answer', () => {
    open(mcDone(false, '0'));
    expect(text()).toContain('No XP this time');
  });

  it('counts down and asks the server for the outcome when time runs out', () => {
    vi.useFakeTimers();
    open({ ...mcInProgress, secondsRemaining: 3 });
    expect(text()).toContain('3s');

    vi.advanceTimersByTime(1000);
    fixture.detectChanges();
    expect(text()).toContain('2s');

    vi.advanceTimersByTime(2000);
    const req = http.expectOne('/api/daily');
    req.flush({
      ...mcInProgress,
      state: 'COMPLETED',
      secondsRemaining: null,
      result: { correct: false, timedOut: true, points: 0, submittedAnswer: null, correctAnswer: '1', explanation: 'Because b.' },
    });
    fixture.detectChanges();
    expect(text()).toContain("Time's up");
    expect(text()).toContain('Because b.');
  });

  it('reloads the real state after a conflict', () => {
    open(mcInProgress);
    (el().querySelectorAll('input[type=radio]')[0] as HTMLInputElement).click();
    fixture.detectChanges();
    button('Submit').click();
    http.expectOne('/api/daily/answer').flush({ detail: 'You have already answered' }, { status: 409, statusText: 'Conflict' });
    http.expectOne('/api/daily').flush(mcDone(true, '1'));
    fixture.detectChanges();
    expect(text()).toContain('Correct!');
  });

  it('explains when there is no challenge yet', () => {
    fixture = TestBed.createComponent(Play);
    fixture.detectChanges();
    http.expectOne('/api/daily').flush({ detail: 'x' }, { status: 503, statusText: 'Service Unavailable' });
    fixture.detectChanges();
    expect(text()).toContain('no challenge today');
  });
});
