import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { DailyApi } from './daily.api';

describe('DailyApi', () => {
  it('uses the expected endpoints', () => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    const api = TestBed.inject(DailyApi);
    const http = TestBed.inject(HttpTestingController);

    api.today().subscribe();
    expect(http.expectOne('/api/daily').request.method).toBe('GET');

    api.start().subscribe();
    expect(http.expectOne('/api/daily/start').request.method).toBe('POST');

    api.answer('2').subscribe();
    const answer = http.expectOne('/api/daily/answer');
    expect(answer.request.body).toEqual({ answer: '2' });
    http.verify();
  });
});
