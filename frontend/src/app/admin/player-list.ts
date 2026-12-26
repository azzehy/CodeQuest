import { HttpErrorResponse } from '@angular/common/http';
import { DatePipe } from '@angular/common';
import { Component, effect, inject, signal } from '@angular/core';
import { AdminPlayer, PlayerAdminApi } from './player.api';

const PAGE_SIZE = 20;

@Component({
  selector: 'app-player-list',
  imports: [DatePipe],
  templateUrl: './player-list.html',
  styleUrl: './admin.scss',
})
export class PlayerList {
  private readonly api = inject(PlayerAdminApi);

  protected readonly query = signal('');
  protected readonly page = signal(0);
  protected readonly items = signal<AdminPlayer[]>([]);
  protected readonly total = signal(0);
  protected readonly pages = signal(1);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);

  constructor() {
    effect((onCleanup) => {
      this.loading.set(true);
      const sub = this.api.list(this.query(), this.page(), PAGE_SIZE).subscribe({
        next: (r) => {
          this.error.set(null);
          this.items.set(r.items);
          this.total.set(r.totalItems);
          this.pages.set(Math.max(1, Math.ceil(r.totalItems / PAGE_SIZE)));
          this.loading.set(false);
        },
        error: (e: HttpErrorResponse) => {
          this.error.set(e.error?.detail ?? 'Could not load players.');
          this.loading.set(false);
        },
      });
      // A newer search or page cancels the older request, so a slow answer can never overwrite fresh results.
      onCleanup(() => sub.unsubscribe());
    });
  }

  protected search(text: string): void {
    this.page.set(0);
    this.query.set(text.trim());
  }

  protected go(page: number): void {
    this.page.set(Math.max(0, page));
  }
}
