import { Component, effect, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './auth/auth.service';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './app.html',
  styleUrl: './app.scss',
})
export class App {
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly title = 'CodeQuest';

  constructor() {
    // Load the profile once signed in so the nav can show admin links; the server still enforces roles.
    effect(() => {
      if (this.auth.isLoggedIn() && !this.auth.profile()) {
        this.auth.loadProfile().subscribe({ error: () => undefined });
      }
    });
  }

  protected logout(): void {
    const done = () => void this.router.navigate(['/login']);
    this.auth.logout().subscribe({ next: done, error: done });
  }
}
