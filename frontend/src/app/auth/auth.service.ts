import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, finalize, map, shareReplay, tap, throwError } from 'rxjs';
import { AuthResponse, PlayerProfile, RegisterRequest } from './auth.models';

const ACCESS_KEY = 'cq.access';
const REFRESH_KEY = 'cq.refresh';

/**
 * Holds the session tokens. Tokens live in localStorage so a reload keeps the user signed in;
 * the trade-off is that any XSS could read them, so never render untrusted HTML.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);

  private readonly access = signal<string | null>(localStorage.getItem(ACCESS_KEY));
  private readonly refreshToken = signal<string | null>(localStorage.getItem(REFRESH_KEY));
  private inflightRefresh?: Observable<void>;

  /** A refresh token means we can (re)obtain access, so that is what "signed in" means. */
  readonly isLoggedIn = computed(() => this.refreshToken() !== null);

  /** The signed-in player's profile, loaded on demand (see loadProfile). */
  readonly profile = signal<PlayerProfile | null>(null);
  readonly isAdmin = computed(() => this.profile()?.role === 'ADMIN');

  accessToken(): string | null {
    return this.access();
  }

  hasRefreshToken(): boolean {
    return this.refreshToken() !== null;
  }

  register(request: RegisterRequest): Observable<void> {
    return this.http.post<AuthResponse>('/api/auth/register', request).pipe(
      tap((r) => this.store(r)),
      map(() => undefined),
    );
  }

  login(login: string, password: string): Observable<void> {
    return this.http.post<AuthResponse>('/api/auth/login', { login, password }).pipe(
      tap((r) => this.store(r)),
      map(() => undefined),
    );
  }

  /**
   * Refresh tokens are single use and reuse revokes the whole session, so concurrent callers
   * must share one in-flight request instead of each sending the same token.
   */
  refresh(): Observable<void> {
    if (!this.inflightRefresh) {
      const token = this.refreshToken();
      if (!token) {
        return throwError(() => new Error('No refresh token'));
      }
      this.inflightRefresh = this.http
        .post<AuthResponse>('/api/auth/refresh', { refreshToken: token })
        .pipe(
          tap((r) => this.store(r)),
          map(() => undefined),
          finalize(() => (this.inflightRefresh = undefined)),
          shareReplay({ bufferSize: 1, refCount: false }),
        );
    }
    return this.inflightRefresh;
  }

  /** Tells the server to revoke the refresh token, then forgets the session locally either way. */
  logout(): Observable<void> {
    const token = this.refreshToken();
    this.clear();
    if (!token) {
      return new Observable<void>((s) => {
        s.next();
        s.complete();
      });
    }
    return this.http.post<void>('/api/auth/logout', { refreshToken: token });
  }

  me(): Observable<PlayerProfile> {
    return this.http.get<PlayerProfile>('/api/me');
  }

  /** Fetches the profile and remembers it so the UI can show role-specific links. */
  loadProfile(): Observable<PlayerProfile> {
    return this.me().pipe(tap((p) => this.profile.set(p)));
  }

  clear(): void {
    localStorage.removeItem(ACCESS_KEY);
    localStorage.removeItem(REFRESH_KEY);
    this.access.set(null);
    this.refreshToken.set(null);
    this.profile.set(null);
  }

  private store(r: AuthResponse): void {
    localStorage.setItem(ACCESS_KEY, r.accessToken);
    localStorage.setItem(REFRESH_KEY, r.refreshToken);
    this.access.set(r.accessToken);
    this.refreshToken.set(r.refreshToken);
  }
}
