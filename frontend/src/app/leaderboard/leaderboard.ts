import { Component, computed, inject, signal } from '@angular/core';
import { LeaderboardApi, LeaderboardPage, LeaderboardScope } from './leaderboard.api';

const PAGE_SIZE = 20;

@Component({
  selector: 'app-leaderboard',
  templateUrl: './leaderboard.html',
  styleUrl: './leaderboard.scss',
})
export class Leaderboard {
  private readonly api = inject(LeaderboardApi);

  protected readonly scope = signal<LeaderboardScope>('daily');
  protected readonly page = signal(0);
  protected readonly data = signal<LeaderboardPage | null>(null);
  protected readonly loading = signal(true);
  protected readonly error = signal('');

  protected readonly pageCount = computed(() => {
    const d = this.data();
    return d ? Math.max(1, Math.ceil(d.total / d.size)) : 1;
  });

  /** Guards against an older, slower response overwriting a newer one after quick clicks. */
  private requestId = 0;

  constructor() {
    this.load();
  }

  protected choose(scope: LeaderboardScope): void {
    if (scope !== this.scope()) {
      this.scope.set(scope);
      this.page.set(0);
      this.load();
    }
  }

  protected go(delta: number): void {
    const next = this.page() + delta;
    if (next >= 0 && next < this.pageCount()) {
      this.page.set(next);
      this.load();
    }
  }

  protected load(): void {
    const id = ++this.requestId;
    this.loading.set(true);
    this.error.set('');
    this.api.load(this.scope(), this.page(), PAGE_SIZE).subscribe({
      next: (d) => {
        if (id === this.requestId) {
          this.data.set(d);
          this.loading.set(false);
        }
      },
      error: () => {
        if (id === this.requestId) {
          this.error.set('Could not load the leaderboard. Please try again.');
          this.loading.set(false);
        }
      },
    });
  }
}
