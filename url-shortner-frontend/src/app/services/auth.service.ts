import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, BehaviorSubject, tap } from 'rxjs';
import { AppConfigService } from './app-config.service';
import { Router } from '@angular/router';

export interface AuthResponse {
  token: string;
}

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  /** Tracks token presence for the UI. Expiration is checked by the backend. */
  private loggedIn = new BehaviorSubject<boolean>(this.hasToken());
  public isLoggedIn$ = this.loggedIn.asObservable();

  constructor(
    private http: HttpClient,
    private configService: AppConfigService,
    private router: Router
  ) { }

  private hasToken(): boolean {
    return !!localStorage.getItem('token');
  }

  isLoggedIn(): boolean {
    return this.loggedIn.value;
  }

  getToken(): string | null {
    return localStorage.getItem('token');
  }

  register(user: any): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(`${this.configService.apiUrl}/api/auth/register`, user)
      .pipe(tap(res => this.handleAuth(res)));
  }

  login(credentials: any): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(`${this.configService.apiUrl}/api/auth/authenticate`, credentials)
      .pipe(tap(res => this.handleAuth(res)));
  }

  private handleAuth(res: AuthResponse) {
    localStorage.setItem('token', res.token);
    this.loggedIn.next(true);
  }

  logout() {
    localStorage.removeItem('token');
    this.loggedIn.next(false);
    this.router.navigate(['/login']);
  }
}
