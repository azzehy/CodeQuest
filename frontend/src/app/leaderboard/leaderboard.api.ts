import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export type LeaderboardScope = 'daily' | 'all-time';

export interface LeaderboardEntry {
  rank: number;
  username: string;
  score: number;
  level: number | null;
  you: boolean;
}

export interface MyRank {
  rank: number;
  score: number;
}

export interface LeaderboardPage {
  scope: LeaderboardScope;
  date: string | null;
  page: number;
  size: number;
  total: number;
  entries: LeaderboardEntry[];
  me: MyRank | null;
}

@Injectable({ providedIn: 'root' })
export class LeaderboardApi {
  private readonly http = inject(HttpClient);

  load(scope: LeaderboardScope, page: number, size: number): Observable<LeaderboardPage> {
    const params = new HttpParams().set('scope', scope).set('page', page).set('size', size);
    return this.http.get<LeaderboardPage>('/api/leaderboard', { params });
  }
}
