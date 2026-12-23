import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ChallengeApi } from './challenge.api';

describe('ChallengeApi', () => {
  let api: ChallengeApi;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(ChallengeApi);
    http = TestBed.inject(HttpTestingController);
  });

  it('sends only the filters that are set', () => {
    api.list({ status: 'DRAFT', type: '', category: 'git', page: 0, size: 20 }).subscribe();
    const req = http.expectOne((r) => r.url === '/api/admin/challenges');
    expect(req.request.params.get('status')).toBe('DRAFT');
    expect(req.request.params.has('type')).toBe(false);
    expect(req.request.params.get('category')).toBe('git');
    expect(req.request.params.get('page')).toBe('0');
    req.flush({ items: [], page: 0, size: 20, totalItems: 0 });
  });

  it('posts workflow transitions to the matching endpoint', () => {
    api.transition('abc', 'send-back').subscribe();
    const req = http.expectOne('/api/admin/challenges/abc/send-back');
    expect(req.request.method).toBe('POST');
    req.flush({});
  });

  it('checks an answer without touching other state', () => {
    api.check('abc', '1').subscribe();
    const req = http.expectOne('/api/admin/challenges/abc/check');
    expect(req.request.body).toEqual({ answer: '1' });
    req.flush({ correct: true, explanation: 'x' });
  });
});
