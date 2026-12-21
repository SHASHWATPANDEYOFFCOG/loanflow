import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { apiMessage } from '../../core/interceptors';
import { ToastService } from '../../core/toast.service';
import { BrandPanelComponent } from './brand-panel.component';

@Component({
  selector: 'lf-register',
  imports: [ReactiveFormsModule, RouterLink, BrandPanelComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './auth-layout.scss',
  styles: `
    .strength { display: flex; gap: 4px; margin-top: 2px; }
    .strength span { flex: 1; height: 4px; border-radius: 4px; background: var(--lf-surface-3); transition: background var(--lf-dur); }
    .strength.s1 span:nth-child(-n+1) { background: var(--lf-red-500); }
    .strength.s2 span:nth-child(-n+2) { background: var(--lf-amber-500); }
    .strength.s3 span:nth-child(-n+3) { background: var(--lf-emerald-500); }
    .two { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; }
    @media (max-width: 480px) { .two { grid-template-columns: 1fr; } }
  `,
  template: `
    <div class="auth">
      <lf-brand-panel />
      <section class="form-panel">
        <div class="form-box">
          <h2>Create your account</h2>
          <p>Apply in minutes. Bring six months of bank statement and we'll do the rest.</p>

          @if (error()) {
            <div class="alert danger mt-4" role="alert"><span class="icon filled">error</span><div>{{ error() }}</div></div>
          }

          <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
            <div class="field">
              <label for="fullName">Full name</label>
              <input id="fullName" class="input" formControlName="fullName" autocomplete="name" placeholder="As on your PAN card" />
              @if (invalid('fullName')) { <span class="error">Enter your full name</span> }
            </div>
            <div class="field">
              <label for="email">Email</label>
              <input id="email" class="input" type="email" formControlName="email" autocomplete="email" placeholder="you@example.com" />
              @if (invalid('email')) { <span class="error">Enter a valid email address</span> }
            </div>
            <div class="two">
              <div class="field">
                <label for="income">Monthly income</label>
                <div class="input-group">
                  <span class="prefix">₹</span>
                  <input id="income" class="input has-prefix" type="number" min="0" step="1000" formControlName="monthlyIncome" placeholder="35000" />
                </div>
                @if (invalid('monthlyIncome')) { <span class="error">Enter your monthly income</span> }
              </div>
              <div class="field">
                <label for="phone">Mobile <span class="subtle">(optional)</span></label>
                <input id="phone" class="input" formControlName="phone" inputmode="numeric" maxlength="10" placeholder="9876543210" />
                @if (invalid('phone')) { <span class="error">10-digit mobile starting 6–9</span> }
              </div>
            </div>
            <div class="field">
              <label for="password">Password</label>
              <input id="password" class="input" type="password" formControlName="password" autocomplete="new-password" placeholder="At least 8 characters, a letter and a number" />
              <div class="strength" [class]="'strength s' + strength()" aria-hidden="true"><span></span><span></span><span></span></div>
              @if (invalid('password')) { <span class="error">8+ characters with at least one letter and one number</span> }
            </div>
            <label class="check">
              <input type="checkbox" formControlName="consent" />
              <span>I agree that LoanFlow may analyse my bank statement to assess this loan. My data is never shared.</span>
            </label>
            <button class="btn primary lg block" type="submit" [disabled]="loading()">
              @if (loading()) { <span class="spinner"></span> Creating account… } @else { Create account }
            </button>
          </form>
          <p class="switch">Already have an account? <a routerLink="/login">Sign in</a></p>
        </div>
      </section>
    </div>
  `,
})
export class RegisterComponent {
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);

  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly form = this.fb.group({
    fullName: ['', [Validators.required, Validators.maxLength(120)]],
    email: ['', [Validators.required, Validators.email]],
    monthlyIncome: [null as number | null, [Validators.required, Validators.min(0)]],
    phone: ['', Validators.pattern(/^$|^[6-9]\d{9}$/)],
    password: ['', [Validators.required, Validators.minLength(8), Validators.pattern(/^(?=.*[A-Za-z])(?=.*\d).+$/)]],
    consent: [false, Validators.requiredTrue],
  });

  private readonly password = toSignal(this.form.controls.password.valueChanges, { initialValue: '' });
  protected readonly strength = computed(() => {
    const p = this.password();
    if (!p) return 0;
    let s = 1;
    if (p.length >= 8 && /\d/.test(p) && /[A-Za-z]/.test(p)) s = 2;
    if (s === 2 && p.length >= 10 && /[^A-Za-z0-9]/.test(p)) s = 3;
    return s;
  });

  protected invalid(name: keyof typeof this.form.controls): boolean {
    const c = this.form.controls[name];
    return c.touched && c.invalid;
  }

  protected submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      if (!this.form.controls.consent.value) {
        this.error.set('Please accept the statement-analysis consent to continue.');
      }
      return;
    }
    this.loading.set(true);
    this.error.set(null);
    const v = this.form.getRawValue();
    this.auth
      .register({
        fullName: v.fullName.trim(),
        email: v.email.trim(),
        password: v.password,
        monthlyIncome: Number(v.monthlyIncome),
        phone: v.phone || undefined,
      })
      .subscribe({
        next: (res) => {
          this.toast.success(`Welcome to LoanFlow, ${res.user.fullName.split(' ')[0]}!`);
          void this.router.navigateByUrl('/overview');
        },
        error: (err: unknown) => {
          this.loading.set(false);
          this.error.set(apiMessage(err, 'Could not create your account'));
        },
      });
  }
}
