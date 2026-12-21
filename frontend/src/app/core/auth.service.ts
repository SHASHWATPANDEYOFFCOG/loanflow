import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, tap } from 'rxjs';
import { AuthResponse, RegisterRequest, Role, User } from './models';

const TOKEN_KEY = 'lf.token';
const USER_KEY = 'lf.user';
const EXPIRES_KEY = 'lf.expires';

/** Landing page for each role after sign-in. */
export const HOME_BY_ROLE: Record<Role, string> = {
  APPLICANT: '/overview',
  LOAN_OFFICER: '/review',
  MANAGER: '/manager',
  ADMIN: '/admin/products',
};

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  private readonly _user = signal<User | null>(this.restoreUser());
  readonly user = this._user.asReadonly();
  readonly isLoggedIn = computed(() => this._user() !== null);
  readonly role = computed(() => this._user()?.role ?? null);
  readonly firstName = computed(() => this._user()?.fullName.split(' ')[0] ?? '');
  readonly initials = computed(() =>
    (this._user()?.fullName ?? '')
      .split(' ')
      .filter(Boolean)
      .slice(0, 2)
      .map((p) => p[0]!.toUpperCase())
      .join(''),
  );

  get token(): string | null {
    const token = localStorage.getItem(TOKEN_KEY);
    const expires = localStorage.getItem(EXPIRES_KEY);
    if (!token || (expires && Date.parse(expires) <= Date.now())) {
      return null;
    }
    return token;
  }

  login(email: string, password: string): Observable<AuthResponse> {
    return this.http.post<AuthResponse>('/api/auth/login', { email, password }).pipe(tap((r) => this.store(r)));
  }

  register(request: RegisterRequest): Observable<AuthResponse> {
    return this.http.post<AuthResponse>('/api/auth/register', request).pipe(tap((r) => this.store(r)));
  }

  refreshMe(): Observable<User> {
    return this.http.get<User>('/api/auth/me').pipe(tap((u) => this.setUser(u)));
  }

  updateProfile(body: { fullName: string; phone: string | null; monthlyIncome: number }): Observable<User> {
    return this.http.put<User>('/api/users/me', body).pipe(tap((u) => this.setUser(u)));
  }

  hasRole(...roles: Role[]): boolean {
    const role = this._user()?.role;
    return !!role && roles.includes(role);
  }

  home(): string {
    const role = this._user()?.role;
    return role ? HOME_BY_ROLE[role] : '/login';
  }

  logout(redirect = true): void {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(USER_KEY);
    localStorage.removeItem(EXPIRES_KEY);
    this._user.set(null);
    if (redirect) {
      void this.router.navigate(['/login']);
    }
  }

  private store(response: AuthResponse): void {
    localStorage.setItem(TOKEN_KEY, response.token);
    localStorage.setItem(EXPIRES_KEY, response.expiresAt);
    this.setUser(response.user);
  }

  private setUser(user: User): void {
    localStorage.setItem(USER_KEY, JSON.stringify(user));
    this._user.set(user);
  }

  private restoreUser(): User | null {
    try {
      const raw = localStorage.getItem(USER_KEY);
      const expires = localStorage.getItem(EXPIRES_KEY);
      if (!raw || !localStorage.getItem(TOKEN_KEY) || (expires && Date.parse(expires) <= Date.now())) {
        return null;
      }
      return JSON.parse(raw) as User;
    } catch {
      return null;
    }
  }
}
