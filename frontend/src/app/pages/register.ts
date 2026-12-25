import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../auth/auth.service';

@Component({
  selector: 'app-register',
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <h2>Create account</h2>
    <form [formGroup]="form" (ngSubmit)="submit()">
      <label>Username
        <input formControlName="username" autocomplete="username" />
        <small>3-30 characters: letters, digits, underscore.</small>
      </label>
      <label>Email
        <input type="email" formControlName="email" autocomplete="email" />
      </label>
      <label>Password
        <input type="password" formControlName="password" autocomplete="new-password" />
        <small>8-72 characters.</small>
      </label>
      @if (error()) {
        <p class="error" role="alert">{{ error() }}</p>
      }
      <button type="submit" [disabled]="form.invalid || busy()">Register</button>
    </form>
    <p>Already registered? <a routerLink="/login">Sign in</a></p>
  `,
  styleUrl: './forms.scss',
})
export class Register {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly form = this.fb.nonNullable.group({
    username: ['', [Validators.required, Validators.minLength(3), Validators.maxLength(30), Validators.pattern(/^[A-Za-z0-9_]+$/)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
    password: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72)]],
  });

  protected submit(): void {
    if (this.form.invalid) return;
    this.busy.set(true);
    this.error.set(null);
    this.auth.register(this.form.getRawValue()).subscribe({
      next: () => void this.router.navigate(['/play']),
      error: (e: HttpErrorResponse) => {
        this.busy.set(false);
        this.error.set(
          e.status === 409
            ? (e.error?.detail ?? 'That username or email is already registered.')
            : e.status === 429
              ? 'Too many attempts. Please wait a minute and try again.'
              : 'Could not register. Check your details and try again.',
        );
      },
    });
  }
}
