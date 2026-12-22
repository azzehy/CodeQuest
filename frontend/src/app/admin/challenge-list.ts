import { HttpErrorResponse } from '@angular/common/http';
import { Component, effect, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ChallengeApi, ChallengeStatus, ChallengeSummary, ChallengeType } from './challenge.api';

@Component({
  selector: 'app-challenge-list',
  imports: [FormsModule, RouterLink],
  template: `
    <div class="head">
      <h2>Challenges</h2>
      <a routerLink="/admin/challenges/new" class="button">New challenge</a>
    </div>

    <div class="filters">
      <label>Status
        <select [ngModel]="status()" (ngModelChange)="setStatus($event)">
          <option value="">All</option>
          @for (s of statuses; track s) { <option [value]="s">{{ s }}</option> }
        </select>
      </label>
      <label>Type
        <select [ngModel]="type()" (ngModelChange)="setType($event)">
          <option value="">All</option>
          <option value="MULTIPLE_CHOICE">Multiple choice</option>
          <option value="CODE_OUTPUT">Code output</option>
        </select>
      </label>
      <label>Category
        <input [ngModel]="category()" (ngModelChange)="setCategory($event)" placeholder="e.g. git" />
      </label>
    </div>

    @if (error()) { <p class="error" role="alert">{{ error() }}</p> }

    <table>
      <thead>
        <tr><th>Title</th><th>Category</th><th>Difficulty</th><th>Type</th><th>Status</th></tr>
      </thead>
      <tbody>
        @for (c of items(); track c.id) {
          <tr>
            <td><a [routerLink]="['/admin/challenges', c.id]">{{ c.title }}</a></td>
            <td>{{ c.category }}</td>
            <td>{{ c.difficulty }}</td>
            <td>{{ c.type === 'MULTIPLE_CHOICE' ? 'Multiple choice' : 'Code output' }}</td>
            <td><span class="badge" [class]="c.status.toLowerCase()">{{ c.status }}</span></td>
          </tr>
        } @empty {
          <tr><td colspan="5">No challenges match.</td></tr>
        }
      </tbody>
    </table>

    <div class="pager">
      <button type="button" (click)="go(page() - 1)" [disabled]="page() === 0">Previous</button>
      <span>Page {{ page() + 1 }} of {{ pages() }} ({{ total() }} total)</span>
      <button type="button" (click)="go(page() + 1)" [disabled]="page() + 1 >= pages()">Next</button>
    </div>
  `,
  styleUrl: './admin.scss',
})
export class ChallengeList {
  private readonly api = inject(ChallengeApi);

  protected readonly statuses: ChallengeStatus[] = ['DRAFT', 'REVIEWED', 'PUBLISHED', 'RETIRED'];
  protected readonly status = signal<ChallengeStatus | ''>('');
  protected readonly type = signal<ChallengeType | ''>('');
  protected readonly category = signal('');
  protected readonly page = signal(0);
  protected readonly pages = signal(1);
  protected readonly total = signal(0);
  protected readonly items = signal<ChallengeSummary[]>([]);
  protected readonly error = signal<string | null>(null);

  private readonly pageSize = 20;

  constructor() {
    effect((onCleanup) => {
      const filter = {
        status: this.status(),
        type: this.type(),
        category: this.category().trim(),
        page: this.page(),
        size: this.pageSize,
      };
      const sub = this.api.list(filter).subscribe({
        next: (r) => {
          this.error.set(null);
          this.items.set(r.items);
          this.total.set(r.totalItems);
          this.pages.set(Math.max(1, Math.ceil(r.totalItems / this.pageSize)));
        },
        error: (e: HttpErrorResponse) => this.error.set(e.error?.detail ?? 'Could not load challenges.'),
      });
      // A newer filter cancels the older request so a slow response can never overwrite fresh results.
      onCleanup(() => sub.unsubscribe());
    });
  }

  protected setStatus(v: ChallengeStatus | ''): void {
    this.page.set(0);
    this.status.set(v);
  }

  protected setType(v: ChallengeType | ''): void {
    this.page.set(0);
    this.type.set(v);
  }

  protected setCategory(v: string): void {
    this.page.set(0);
    this.category.set(v);
  }

  protected go(page: number): void {
    this.page.set(Math.max(0, page));
  }
}
