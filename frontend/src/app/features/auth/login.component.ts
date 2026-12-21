import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { apiMessage } from '../../core/interceptors';
import { ToastService } from '../../core/toast.service';
import { BrandPanelComponent } from './brand-panel.component';

interface DemoAccount {
  label: string;
  sub: string;
  email: string;
  color: string;
}

const DEMO_PASSWORD = 'Password@123';

@Component({
  selector: 'lf-login',
  imports: [ReactiveFormsModule, RouterLink, BrandPanelComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './auth-layout.scss',
  template: `
    <div class="auth">
      <lf-brand-panel />
      <section class="form-panel">
        <div class="form-box">
          <h2>Welcome back</h2>
          <p>Sign in to track applications, see your FairScore and make decisions.</p>

          @if (error()) {
            <div class="alert danger mt-4" role="alert">
              <span class="icon filled">error</span>
              <div>{{ error() }}</div>
            </div>
          }

          <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
            <div class="field">
              <label for="email">Email</label>
              <input id="email" class="input" type="email" formControlName="email" autocomplete="email" placeholder="you@example.com" />
              @if (form.controls.email.touched && form.controls.email.invalid) {
                <span class="error"><span class="icon sm">error</span>Enter a valid email address</span>
              }
            </div>
            <div class="field">
              <label for="password">Password</label>
              <div class="pw">
                <input
                  id="password"
                  class="input"
                  [type]="showPassword() ? 'text' : 'password'"
                  formControlName="password"
                  autocomplete="current-password"
                  placeholder="Your password"
                />
                <button type="button" class="btn ghost icon-only sm toggle" (click)="showPassword.set(!showPassword())"
                        [attr.aria-label]="showPassword() ? 'Hide password' : 'Show password'">
                  <span class="icon sm">{{ showPassword() ? 'visibility_off' : 'visibility' }}</span>
                </button>
              </div>
              @if (form.controls.password.touched && form.controls.password.invalid) {
                <span class="error"><span class="icon sm">error</span>Enter your password</span>
              }
            </div>
            <button class="btn primary lg block" type="submit" [disabled]="loading()">
              @if (loading()) { <span class="spinner"></span> Signing in… } @else { Sign in <span class="icon sm">arrow_forward</span> }
            </button>
          </form>

          <p class="switch">New to LoanFlow? <a routerLink="/register">Create an account</a></p>

          <div class="demo">
            <div class="demo-title">Try a demo account · password {{ demoPassword }}</div>
            <div class="demo-grid">
              @for (d of demos; track d.email) {
                <button type="button" class="demo-btn" (click)="useDemo(d)" [attr.aria-label]="'Sign in as ' + d.label">
                  <span class="ava" [style.background]="d.color">{{ d.label.charAt(0) }}</span>
                  <span><span class="t">{{ d.label }}</span><br /><span class="s">{{ d.sub }}</span></span>
                </button>
              }
            </div>
          </div>
        </div>
      </section>
    </div>
  `,
})
export class LoginComponent {
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly toast = inject(ToastService);

  protected readonly demoPassword = DEMO_PASSWORD;
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly showPassword = signal(false);

  protected readonly form = this.fb.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', Validators.required],
  });

  protected readonly demos: DemoAccount[] = [
    { label: 'Priya', sub: 'Salaried · strong profile', email: 'priya@loanflow.in', color: '#059669' },
    { label: 'Arjun', sub: 'Gig worker · draft', email: 'arjun@loanflow.in', color: '#1E4FD8' },
    { label: 'Karthik', sub: 'Irregular income', email: 'karthik@loanflow.in', color: '#DC2626' },
    { label: 'Neha', sub: 'Loan officer', email: 'officer@loanflow.in', color: '#7C3AED' },
    { label: 'Anita', sub: 'Branch manager', email: 'manager@loanflow.in', color: '#0891B2' },
    { label: 'Vikram', sub: 'Administrator', email: 'admin@loanflow.in', color: '#0B1F3A' },
  ];

  protected useDemo(d: DemoAccount): void {
    this.form.setValue({ email: d.email, password: DEMO_PASSWORD });
    this.submit();
  }

  protected submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.loading.set(true);
    this.error.set(null);
    const { email, password } = this.form.getRawValue();
    this.auth.login(email.trim(), password).subscribe({
      next: (res) => {
        this.loading.set(false);
        this.toast.success(`Welcome back, ${res.user.fullName.split(' ')[0]}`);
        const returnUrl = this.route.snapshot.queryParamMap.get('returnUrl');
        void this.router.navigateByUrl(returnUrl && returnUrl !== '/' ? returnUrl : this.auth.home());
      },
      error: (err: unknown) => {
        this.loading.set(false);
        this.error.set(apiMessage(err, 'Incorrect email or password'));
      },
    });
  }
}
