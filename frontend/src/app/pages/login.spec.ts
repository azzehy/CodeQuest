import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { Login } from './login';

describe('Login', () => {
  function submit(status: number) {
    TestBed.configureTestingModule({
      imports: [Login],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Login);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const [login, password] = Array.from(el.querySelectorAll('input')) as HTMLInputElement[];
    login.value = 'someone';
    login.dispatchEvent(new Event('input'));
    password.value = 'some-password';
    password.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    http.expectOne('/api/auth/login').flush({}, { status, statusText: 'x' });
    fixture.detectChanges();
    return el.textContent ?? '';
  }

  it('explains a throttled login instead of blaming the password', () => {
    expect(submit(429)).toContain('Too many attempts');
  });

  it('still reports wrong credentials on 401', () => {
    expect(submit(401)).toContain('Wrong username/email or password');
  });
});
