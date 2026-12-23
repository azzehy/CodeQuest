import { RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { CodePreview } from '../shared/code-preview';
import { CodePublic, DailyApi, DailyView, McPublic } from './daily.api';

@Component({
  selector: 'app-play',
  imports: [FormsModule, RouterLink, CodePreview],
  templateUrl: './play.html',
  styleUrl: './play.scss',
})
export class Play implements OnInit {
  private readonly api = inject(DailyApi);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly view = signal<DailyView | null>(null);
  protected readonly loading = signal(true);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly remaining = signal(0);

  /** Answer inputs: the chosen option index (multiple choice) or the typed output (code). */
  protected readonly selected = signal<number | null>(null);
  protected readonly typed = signal('');

  protected readonly mc = computed(() =>
    this.view()?.type === 'MULTIPLE_CHOICE' ? (this.view()?.challenge as McPublic | null) : null,
  );
  protected readonly code = computed(() =>
    this.view()?.type === 'CODE_OUTPUT' ? (this.view()?.challenge as CodePublic | null) : null,
  );
  protected readonly canSubmit = computed(() =>
    this.view()?.type === 'MULTIPLE_CHOICE' ? this.selected() !== null : this.typed().trim().length > 0,
  );
  protected readonly urgent = computed(() => this.remaining() <= 10);

  private timer?: ReturnType<typeof setInterval>;
  private deadline = 0;

  constructor() {
    this.destroyRef.onDestroy(() => this.stopTimer());
  }

  ngOnInit(): void {
    this.refresh();
  }

  protected start(): void {
    this.run(this.api.start());
  }

  protected submit(): void {
    if (!this.canSubmit()) return;
    const answer = this.view()?.type === 'MULTIPLE_CHOICE' ? String(this.selected()) : this.typed();
    this.run(this.api.answer(answer));
  }

  /** Text for the player's own answer and the right one, resolved to option text for multiple choice. */
  protected describe(raw: string | null): string {
    if (raw === null || raw === '') return '(no answer)';
    const options = this.mc()?.options;
    return options ? (options[Number(raw)] ?? raw) : raw;
  }

  private refresh(): void {
    this.loading.set(true);
    this.api.today().subscribe({
      next: (v) => {
        this.loading.set(false);
        this.apply(v);
      },
      error: (e: HttpErrorResponse) => {
        this.loading.set(false);
        this.fail(e);
      },
    });
  }

  private run(request: ReturnType<DailyApi['start']>): void {
    this.busy.set(true);
    this.error.set(null);
    request.subscribe({
      next: (v) => {
        this.busy.set(false);
        this.apply(v);
      },
      error: (e: HttpErrorResponse) => {
        this.busy.set(false);
        this.fail(e);
        // The server is the source of truth, so after a conflict show what it actually says.
        if (e.status === 409) this.refresh();
      },
    });
  }

  private apply(v: DailyView): void {
    this.error.set(null);
    this.view.set(v);
    this.stopTimer();
    if (v.state === 'IN_PROGRESS' && v.secondsRemaining !== null) {
      this.selected.set(null);
      this.typed.set('');
      this.startTimer(v.secondsRemaining);
    }
  }

  /**
   * The countdown is only a display. Its starting point comes from the server, so a wrong
   * browser clock cannot extend it, and the server decides when time is really up.
   */
  private startTimer(seconds: number): void {
    this.deadline = Date.now() + seconds * 1000;
    this.remaining.set(seconds);
    this.timer = setInterval(() => {
      const left = Math.max(0, Math.ceil((this.deadline - Date.now()) / 1000));
      this.remaining.set(left);
      if (left === 0) {
        this.stopTimer();
        // Ask the server what happened; it records the timeout and returns the result.
        this.refresh();
      }
    }, 1000);
  }

  private stopTimer(): void {
    if (this.timer !== undefined) {
      clearInterval(this.timer);
      this.timer = undefined;
    }
  }

  private fail(e: HttpErrorResponse): void {
    this.error.set(
      e.status === 503
        ? 'There is no challenge today yet. Please check back later.'
        : (e.error?.detail ?? 'Something went wrong. Try again.'),
    );
  }
}
