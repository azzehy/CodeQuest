import { Routes } from '@angular/router';
import { adminGuard, authGuard, guestGuard } from './auth/auth.guard';
import { ChallengeForm } from './admin/challenge-form';
import { ChallengeList } from './admin/challenge-list';
import { PlayerList } from './admin/player-list';
import { Dashboard } from './dashboard/dashboard';
import { Leaderboard } from './leaderboard/leaderboard';
import { Login } from './pages/login';
import { Play } from './play/play';
import { Profile } from './pages/profile';
import { Register } from './pages/register';

export const routes: Routes = [
  { path: 'login', component: Login, canActivate: [guestGuard] },
  { path: 'register', component: Register, canActivate: [guestGuard] },
  { path: 'play', component: Play, canActivate: [authGuard] },
  { path: 'dashboard', component: Dashboard, canActivate: [authGuard] },
  { path: 'leaderboard', component: Leaderboard, canActivate: [authGuard] },
  { path: 'profile', component: Profile, canActivate: [authGuard] },
  { path: 'admin/challenges', component: ChallengeList, canActivate: [adminGuard] },
  { path: 'admin/players', component: PlayerList, canActivate: [adminGuard] },
  { path: 'admin/challenges/new', component: ChallengeForm, canActivate: [adminGuard] },
  { path: 'admin/challenges/:id', component: ChallengeForm, canActivate: [adminGuard] },
  { path: '', pathMatch: 'full', redirectTo: 'play' },
  { path: '**', redirectTo: 'play' },
];
