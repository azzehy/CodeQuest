import { Component, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { toSignal } from '@angular/core/rxjs-interop';
import { catchError, map, of } from 'rxjs';

@Component({
  selector: 'app-root',
  templateUrl: './app.html',
  styleUrl: './app.scss',
})
export class App {
  private readonly http = inject(HttpClient);

  protected readonly title = 'CodeQuest';

  /** M0 smoke check: proves the frontend can reach the backend through the proxy. */
  protected readonly apiStatus = toSignal(
    this.http.get<{ status: string }>('/api/ping').pipe(
      map((r) => r.status),
      catchError(() => of('unreachable')),
    ),
    { initialValue: 'checking...' },
  );
}
