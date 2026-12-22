import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Observable, firstValueFrom } from 'rxjs';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { adminGuard, authGuard, guestGuard } from './auth.guard';

const run = (guard: typeof authGuard) =>
  TestBed.runInInjectionContext(() => guard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot));

describe('guards', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
  });

  it('authGuard redirects anonymous users to /login', () => {
    const result = run(authGuard);
    expect(result instanceof UrlTree).toBe(true);
    expect(TestBed.inject(Router).serializeUrl(result as UrlTree)).toBe('/login');
  });

  it('authGuard allows signed-in users', () => {
    localStorage.setItem('cq.refresh', 'r');
    expect(run(authGuard)).toBe(true);
  });

  it('guestGuard sends signed-in users to /profile', () => {
    localStorage.setItem('cq.refresh', 'r');
    const result = run(guestGuard);
    expect(TestBed.inject(Router).serializeUrl(result as UrlTree)).toBe('/profile');
  });
});

describe('adminGuard', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
  });

  const urlOf = (r: unknown) => TestBed.inject(Router).serializeUrl(r as UrlTree);
  const profile = (role: string) => ({ id: '1', username: 'u', email: 'e', role, createdAt: '', xp: 0, level: 1, currentStreak: 0 });

  it('sends anonymous users to /login', () => {
    expect(urlOf(TestBed.runInInjectionContext(() => adminGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot)))).toBe('/login');
  });

  it('lets admins in and bounces players to /profile', async () => {
    localStorage.setItem('cq.refresh', 'r');
    const http = TestBed.inject(HttpTestingController);

    const admin$ = TestBed.runInInjectionContext(() => adminGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot)) as Observable<unknown>;
    const adminResult = firstValueFrom(admin$);
    http.expectOne('/api/me').flush(profile('ADMIN'));
    expect(await adminResult).toBe(true);

    const player$ = TestBed.runInInjectionContext(() => adminGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot)) as Observable<unknown>;
    const playerResult = firstValueFrom(player$);
    http.expectOne('/api/me').flush(profile('PLAYER'));
    expect(urlOf(await playerResult)).toBe('/profile');
  });
});
