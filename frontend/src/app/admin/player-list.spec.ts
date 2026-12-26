import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { PlayerList } from './player-list';
import { AdminPlayer } from './player.api';

const player = (over: Partial<AdminPlayer>): AdminPlayer => ({
  id: 'id-' + (over.username ?? 'x'),
  username: 'ada',
  email: 'ada@example.com',
  role: 'PLAYER',
  createdAt: '2026-12-20T10:00:00Z',
  xp: 147,
  level: 2,
  currentStreak: 3,
  played: 4,
  lastPlayedOn: '2026-12-25',
  ...over,
});

const page = (items: AdminPlayer[], totalItems = items.length) => ({ items, page: 0, size: 20, totalItems });

describe('PlayerList', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<PlayerList>;
  const el = () => fixture.nativeElement as HTMLElement;
  const text = () => el().textContent ?? '';
  const flush = () => TestBed.tick();
  const load = (q: string | null, pageNo: number) =>
    http.expectOne((r) => r.url === '/api/admin/players' && r.params.get('q') === q && r.params.get('page') === String(pageNo));

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [PlayerList], providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(PlayerList);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('lists players with their details and marks admins', () => {
    load(null, 0).flush(page([player({ username: 'ada' }), player({ username: 'root', email: 'root@example.com', role: 'ADMIN' })]));
    fixture.detectChanges();
    expect(text()).toContain('ada@example.com');
    expect(text()).toContain('147');
    expect(el().querySelectorAll('tbody tr').length).toBe(2);
    expect(el().querySelector('.badge.admin')?.textContent).toContain('admin');
    expect(el().querySelector('[data-testid=total]')?.textContent).toContain('2 players');
  });

  it('searches when the form is submitted and goes back to the first page', () => {
    load(null, 0).flush(page([player({})]));
    fixture.detectChanges();
    const input = el().querySelector('input') as HTMLInputElement;
    input.value = '  bo ';
    el().querySelector('form')!.dispatchEvent(new Event('submit'));
    flush();
    load('bo', 0).flush(page([player({ username: 'bob', email: 'bob@example.com' })]));
    fixture.detectChanges();
    expect(text()).toContain('bob@example.com');
    expect(text()).not.toContain('ada@example.com');
  });

  it('says so when nothing matches', () => {
    load(null, 0).flush(page([]));
    fixture.detectChanges();
    expect(text()).toContain('Nobody has registered yet.');
  });

  it('moves between pages', () => {
    load(null, 0).flush({ items: [player({})], page: 0, size: 20, totalItems: 45 });
    fixture.detectChanges();
    expect(text()).toContain('Page 1 of 3');
    const next = Array.from(el().querySelectorAll('button')).find((b) => b.textContent?.includes('Next')) as HTMLButtonElement;
    next.click();
    flush();
    load(null, 1).flush({ items: [player({ username: 'zed' })], page: 1, size: 20, totalItems: 45 });
    fixture.detectChanges();
    expect(text()).toContain('Page 2 of 3');
    expect(text()).toContain('zed');
  });

  it('shows an error when loading fails', () => {
    load(null, 0).flush({ detail: 'Boom' }, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();
    expect(el().querySelector('[role=alert]')?.textContent).toContain('Boom');
  });
});
