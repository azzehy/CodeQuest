import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AuthService } from './auth.service';

const tokens = (n: number) => ({
  accessToken: `a${n}`,
  refreshToken: `r${n}`,
  tokenType: 'Bearer',
  expiresIn: 900,
});

describe('AuthService', () => {
  let service: AuthService;
  let http: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });

  it('starts logged out', () => {
    expect(service.isLoggedIn()).toBe(false);
  });

  it('stores tokens after login', () => {
    service.login('me', 'pw').subscribe();
    const req = http.expectOne('/api/auth/login');
    expect(req.request.body).toEqual({ login: 'me', password: 'pw' });
    req.flush(tokens(1));
    expect(service.isLoggedIn()).toBe(true);
    expect(service.accessToken()).toBe('a1');
    expect(localStorage.getItem('cq.refresh')).toBe('r1');
  });

  it('shares one in-flight refresh between concurrent callers', () => {
    service.login('me', 'pw').subscribe();
    http.expectOne('/api/auth/login').flush(tokens(1));

    service.refresh().subscribe();
    service.refresh().subscribe();
    const req = http.expectOne('/api/auth/refresh');
    expect(req.request.body).toEqual({ refreshToken: 'r1' });
    req.flush(tokens(2));
    expect(service.accessToken()).toBe('a2');
  });

  it('forgets the session on logout and revokes the token server-side', () => {
    service.login('me', 'pw').subscribe();
    http.expectOne('/api/auth/login').flush(tokens(1));

    service.logout().subscribe();
    expect(service.isLoggedIn()).toBe(false);
    expect(localStorage.getItem('cq.refresh')).toBeNull();
    const req = http.expectOne('/api/auth/logout');
    expect(req.request.body).toEqual({ refreshToken: 'r1' });
    req.flush(null);
  });
});
