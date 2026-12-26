import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { PageResult } from './challenge.api';

export interface AdminPlayer {
  id: string;
  username: string;
  email: string;
  role: 'PLAYER' | 'ADMIN';
  createdAt: string;
  xp: number;
  level: number;
  currentStreak: number;
  played: number;
  lastPlayedOn: string | null;
}

@Injectable({ providedIn: 'root' })
export class PlayerAdminApi {
  private readonly http = inject(HttpClient);

  list(q: string, page: number, size: number): Observable<PageResult<AdminPlayer>> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (q) params = params.set('q', q);
    return this.http.get<PageResult<AdminPlayer>>('/api/admin/players', { params });
  }
}
