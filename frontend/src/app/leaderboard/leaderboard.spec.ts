import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Leaderboard } from './leaderboard';
import { LeaderboardPage } from './leaderboard.api';

const daily = (over: Partial<LeaderboardPage> = {}): LeaderboardPage => ({
  scope: 'daily',
  date: '2026-12-23',
  page: 0,
  size: 20,
  total: 2,
  entries: [
    { rank: 1, username: 'ada', score: 150, level: null, you: false },
    { rank: 2, username: 'bob', score: 133, level: null, you: true },
  ],
  me: { rank: 2, score: 133 },
  ...over,
});

describe('Leaderboard', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<Leaderboard>;
  const el = () => fixture.nativeElement as HTMLElement;
  const text = () => el().textContent ?? '';
  const button = (label: string) =>
    Array.from(el().querySelectorAll('button')).find((b) => b.textContent?.includes(label)) as HTMLButtonElement;
  const expectLoad = (scope: string, page: number) =>
    http.expectOne((r) => r.url === '/api/leaderboard' && r.params.get('scope') === scope && r.params.get('page') === String(page));

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [Leaderboard], providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Leaderboard);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('loads the daily board first and highlights the player', () => {
    expectLoad('daily', 0).flush(daily());
    fixture.detectChanges();
    expect(text()).toContain('ada');
    expect(text()).toContain('150');
    expect(text()).toContain('#2');
    expect(text()).toContain('133 points today');
    expect(el().querySelector('tr.you')?.textContent).toContain('bob');
    expect(text()).not.toContain('Level');
  });

  it('switches to all-time and shows levels', () => {
    expectLoad('daily', 0).flush(daily());
    fixture.detectChanges();
    button('All time').click();
    fixture.detectChanges();
    expectLoad('all-time', 0).flush(
      daily({
        scope: 'all-time',
        date: null,
        entries: [{ rank: 1, username: 'ada', score: 900, level: 4, you: false }],
        total: 1,
        me: null,
      }),
    );
    fixture.detectChanges();
    expect(text()).toContain('Level');
    expect(text()).toContain('900');
    expect(text()).toContain('You are not ranked yet');
  });

  it('pages forward and back', () => {
    expectLoad('daily', 0).flush(daily({ total: 45 }));
    fixture.detectChanges();
    expect(text()).toContain('Page 1 of 3');
    expect(button('Previous').disabled).toBe(true);
    button('Next').click();
    expectLoad('daily', 1).flush(daily({ total: 45, page: 1 }));
    fixture.detectChanges();
    expect(text()).toContain('Page 2 of 3');
    button('Previous').click();
    expectLoad('daily', 0).flush(daily({ total: 45 }));
  });

  it('disables Next on the last page', () => {
    expectLoad('daily', 0).flush(daily({ total: 20 }));
    fixture.detectChanges();
    expect(button('Next').disabled).toBe(true);
  });

  it('explains an empty board', () => {
    expectLoad('daily', 0).flush(daily({ entries: [], total: 0, me: null }));
    fixture.detectChanges();
    expect(text()).toContain('Nobody has scored today yet');
    expect(text()).toContain('no score today yet');
  });

  it('ignores a stale response that arrives after a newer request', () => {
    const first = expectLoad('daily', 0);
    button('All time').click();
    const second = expectLoad('all-time', 0);
    second.flush(daily({ scope: 'all-time', date: null, entries: [{ rank: 1, username: 'newer', score: 5, level: 1, you: false }], total: 1, me: null }));
    first.flush(daily({ entries: [{ rank: 1, username: 'stale', score: 1, level: null, you: false }], total: 1 }));
    fixture.detectChanges();
    expect(text()).toContain('newer');
    expect(text()).not.toContain('stale');
  });

  it('shows an error with a retry', () => {
    expectLoad('daily', 0).flush('boom', { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();
    expect(text()).toContain('Could not load the leaderboard');
    button('Retry').click();
    expectLoad('daily', 0).flush(daily());
  });
});
