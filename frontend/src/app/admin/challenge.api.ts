import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export type Difficulty = 'EASY' | 'MEDIUM' | 'HARD';
export type ChallengeType = 'MULTIPLE_CHOICE' | 'CODE_OUTPUT';
export type ChallengeStatus = 'DRAFT' | 'REVIEWED' | 'PUBLISHED' | 'RETIRED';

export interface MultipleChoiceContent {
  question: string;
  snippet?: string;
  language?: string;
  options: string[];
  correctIndex: number;
  explanation: string;
}

export interface CodeOutputContent {
  language: string;
  languageVersion: string;
  snippet: string;
  expectedOutput: string;
  explanation: string;
}

export type ChallengeContent = MultipleChoiceContent | CodeOutputContent;

export interface ChallengeSummary {
  id: string;
  title: string;
  category: string;
  difficulty: Difficulty;
  type: ChallengeType;
  status: ChallengeStatus;
  authorId: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface ChallengeDetail extends ChallengeSummary {
  reviewerId: string | null;
  content: ChallengeContent;
  publishedAt: string | null;
}

export interface ChallengeInput {
  title: string;
  category: string;
  difficulty: Difficulty;
  type: ChallengeType;
  content: ChallengeContent;
}

export interface PageResult<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
}

export interface ListFilter {
  status?: ChallengeStatus | '';
  type?: ChallengeType | '';
  category?: string;
  page?: number;
  size?: number;
}

export interface CheckResult {
  correct: boolean;
  explanation: string;
}

export type WorkflowAction = 'review' | 'send-back' | 'publish' | 'retire';

@Injectable({ providedIn: 'root' })
export class ChallengeApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/admin/challenges';

  list(filter: ListFilter): Observable<PageResult<ChallengeSummary>> {
    let params = new HttpParams();
    for (const [key, value] of Object.entries(filter)) {
      if (value !== undefined && value !== '') {
        params = params.set(key, String(value));
      }
    }
    return this.http.get<PageResult<ChallengeSummary>>(this.base, { params });
  }

  get(id: string): Observable<ChallengeDetail> {
    return this.http.get<ChallengeDetail>(`${this.base}/${id}`);
  }

  create(input: ChallengeInput): Observable<ChallengeDetail> {
    return this.http.post<ChallengeDetail>(this.base, input);
  }

  update(id: string, input: ChallengeInput): Observable<ChallengeDetail> {
    return this.http.put<ChallengeDetail>(`${this.base}/${id}`, input);
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}`);
  }

  transition(id: string, action: WorkflowAction): Observable<ChallengeDetail> {
    return this.http.post<ChallengeDetail>(`${this.base}/${id}/${action}`, {});
  }

  check(id: string, answer: string): Observable<CheckResult> {
    return this.http.post<CheckResult>(`${this.base}/${id}/check`, { answer });
  }
}
