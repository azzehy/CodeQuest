import { Component, inject } from '@angular/core';
import { DatePipe } from '@angular/common';
import { toSignal } from '@angular/core/rxjs-interop';
import { AuthService } from '../auth/auth.service';

@Component({
  selector: 'app-profile',
  imports: [DatePipe],
  template: `
    <h2>Your profile</h2>
    @if (profile(); as p) {
      <dl>
        <dt>Username</dt><dd>{{ p.username }}</dd>
        <dt>Email</dt><dd>{{ p.email }}</dd>
        <dt>Role</dt><dd>{{ p.role }}</dd>
        <dt>Level</dt><dd>{{ p.level }} ({{ p.xp }} XP)</dd>
        <dt>Streak</dt><dd>{{ p.currentStreak }} days</dd>
        <dt>Joined</dt><dd>{{ p.createdAt | date: 'mediumDate' }}</dd>
      </dl>
    } @else {
      <p>Loading...</p>
    }
  `,
})
export class Profile {
  protected readonly profile = toSignal(inject(AuthService).me());
}
