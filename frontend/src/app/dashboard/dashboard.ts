import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { PlayerStats, StatsApi } from './stats.api';

@Component({
  selector: 'app-dashboard',
  imports: [RouterLink],
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.scss',
})
export class Dashboard {
  private readonly api = inject(StatsApi);

  protected readonly stats = signal<PlayerStats | null>(null);
  protected readonly error = signal('');

  /** Share of the current level already earned, for the progress bar (0 to 100). */
  protected readonly levelPercent = computed(() => {
    const s = this.stats();
    if (!s || s.xpForNextLevel <= 0) {
      return 0;
    }
    return Math.min(100, Math.floor((s.xpIntoLevel / s.xpForNextLevel) * 100));
  });

  protected readonly accuracy = computed(() => {
    const s = this.stats();
    return s && s.played > 0 ? Math.round((s.correct / s.played) * 100) : null;
  });

  constructor() {
    this.api.stats().subscribe({
      next: (s) => this.stats.set(s),
      error: () => this.error.set('Could not load your stats. Please try again.'),
    });
  }
}
