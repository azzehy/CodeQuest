import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ChallengeType, Difficulty } from '../admin/challenge.api';

export type DailyState = 'NOT_STARTED' | 'IN_PROGRESS' | 'COMPLETED';

/** What a player sees of a multiple choice challenge: never the correct option. */
export interface McPublic {
  question: string;
  snippet?: string;
  language?: string;
  options: string[];
}

export interface CodePublic {
  language: string;
  languageVersion: string;
  snippet: string;
}

export interface DailyResult {
  correct: boolean;
  timedOut: boolean;
  points: number;
  submittedAnswer: string | null;
  correctAnswer: string;
  explanation: string;
}

export interface DailyView {
  date: string;
  state: DailyState;
  category: string;
  difficulty: Difficulty;
  type: ChallengeType;
  timeLimitSeconds: number;
  secondsRemaining: number | null;
  title: string | null;
  challenge: McPublic | CodePublic | null;
  result: DailyResult | null;
}

@Injectable({ providedIn: 'root' })
export class DailyApi {
  private readonly http = inject(HttpClient);

  today(): Observable<DailyView> {
    return this.http.get<DailyView>('/api/daily');
  }

  start(): Observable<DailyView> {
    return this.http.post<DailyView>('/api/daily/start', {});
  }

  answer(answer: string): Observable<DailyView> {
    return this.http.post<DailyView>('/api/daily/answer', { answer });
  }
}
