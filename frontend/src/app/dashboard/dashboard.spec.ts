import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { Dashboard } from './dashboard';
import { PlayerStats } from './stats.api';

const stats = (over: Partial<PlayerStats> = {}): PlayerStats => ({
  xp: 150,
  level: 2,
  xpIntoLevel: 50,
  xpForNextLevel: 300,
  currentStreak: 3,
  longestStreak: 5,
  played: 4,
  correct: 3,
  ...over,
});

describe('Dashboard', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<Dashboard>;
  const text = () => (fixture.nativeElement as HTMLElement).textContent ?? '';

  function open(response: PlayerStats | 'fail') {
    fixture = TestBed.createComponent(Dashboard);
    fixture.detectChanges();
    const req = http.expectOne('/api/me/stats');
    if (response === 'fail') {
      req.flush('boom', { status: 500, statusText: 'Server Error' });
    } else {
      req.flush(response);
    }
    fixture.detectChanges();
  }

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [Dashboard],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('shows level, xp, streaks and accuracy', () => {
    open(stats());
    expect(text()).toContain('Level 2');
    expect(text()).toContain('150 XP total');
    expect(text()).toContain('50 / 300 XP to level 3');
    expect(text()).toContain('75%');
    const bar = (fixture.nativeElement as HTMLElement).querySelector('[role=progressbar]')!;
    expect(bar.getAttribute('aria-valuenow')).toBe('16');
    expect((fixture.nativeElement as HTMLElement).querySelector('[data-testid=streak]')!.textContent).toBe('3');
  });

  it('invites a new player to play and shows no accuracy yet', () => {
    open(stats({ xp: 0, level: 1, xpIntoLevel: 0, xpForNextLevel: 300, currentStreak: 0, longestStreak: 0, played: 0, correct: 0 }));
    expect(text()).toContain('You have not played yet');
    expect(text()).toContain('–');
  });

  it('says so when the streak has ended', () => {
    open(stats({ currentStreak: 0 }));
    expect(text()).toContain('Your streak has ended');
  });

  it('shows an error when the stats cannot be loaded', () => {
    open('fail');
    expect(text()).toContain('Could not load your stats');
  });
});
