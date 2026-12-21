import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../core/auth.service';

@Component({
  selector: 'lf-not-found',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="nf">
      <div class="code">404</div>
      <h1>This page took a different path</h1>
      <p class="muted">The link may be old, or the page may have moved.</p>
      <a class="btn primary lg mt-6" [routerLink]="auth.isLoggedIn() ? auth.home() : '/login'">Take me home</a>
    </div>
  `,
  styles: `
    .nf { min-height: 100vh; display: flex; flex-direction: column; align-items: center; justify-content: center; text-align: center; padding: 24px; gap: 8px; animation: lf-fade-up 400ms var(--lf-ease) both; }
    .code { font-size: 120px; font-weight: 800; letter-spacing: -0.06em; line-height: 1; background: linear-gradient(135deg, var(--lf-blue-600), var(--lf-emerald-500)); -webkit-background-clip: text; background-clip: text; color: transparent; }
  `,
})
export class NotFoundComponent {
  protected readonly auth = inject(AuthService);
}
