import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter, Router } from '@angular/router';
import { authInterceptor } from './auth.interceptor';
import { AuthService } from './auth.service';

describe('authInterceptor', () => {
  let client: HttpClient;
  let http: HttpTestingController;
  let auth: AuthService;

  beforeEach(() => {
    localStorage.clear();
    localStorage.setItem('cq.access', 'old');
    localStorage.setItem('cq.refresh', 'r1');
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        provideRouter([]),
      ],
    });
    client = TestBed.inject(HttpClient);
    http = TestBed.inject(HttpTestingController);
    auth = TestBed.inject(AuthService);
  });

  it('adds the bearer token to API calls', () => {
    client.get('/api/me').subscribe();
    const req = http.expectOne('/api/me');
    expect(req.request.headers.get('Authorization')).toBe('Bearer old');
    req.flush({});
  });

  it('does not add a token to auth endpoints', () => {
    client.post('/api/auth/login', {}).subscribe();
    const req = http.expectOne('/api/auth/login');
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush({});
  });

  it('refreshes once on 401 and retries with the new token', () => {
    let result: unknown;
    client.get('/api/me').subscribe((r) => (result = r));
    http.expectOne('/api/me').flush(null, { status: 401, statusText: 'Unauthorized' });

    http.expectOne('/api/auth/refresh').flush({
      accessToken: 'new',
      refreshToken: 'r2',
      tokenType: 'Bearer',
      expiresIn: 900,
    });

    const retry = http.expectOne('/api/me');
    expect(retry.request.headers.get('Authorization')).toBe('Bearer new');
    retry.flush({ username: 'me' });
    expect(result).toEqual({ username: 'me' });
  });

  it('uses a single refresh for concurrent 401s', () => {
    client.get('/api/me').subscribe();
    client.get('/api/other').subscribe();
    http.expectOne('/api/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    http.expectOne('/api/other').flush(null, { status: 401, statusText: 'Unauthorized' });

    http.expectOne('/api/auth/refresh').flush({
      accessToken: 'new',
      refreshToken: 'r2',
      tokenType: 'Bearer',
      expiresIn: 900,
    });
    http.expectOne('/api/me').flush({});
    http.expectOne('/api/other').flush({});
  });

  it('signs out and goes to /login when refresh fails', () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    let failed = false;
    client.get('/api/me').subscribe({ error: () => (failed = true) });
    http.expectOne('/api/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    http.expectOne('/api/auth/refresh').flush(null, { status: 401, statusText: 'Unauthorized' });

    expect(failed).toBe(true);
    expect(auth.isLoggedIn()).toBe(false);
    expect(navigate).toHaveBeenCalledWith(['/login']);
  });
});
