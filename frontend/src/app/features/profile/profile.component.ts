import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { AuthService } from '../../core/auth.service';
import { ROLE_LABEL } from '../../core/format';
import { apiMessage } from '../../core/interceptors';
import { ToastService } from '../../core/toast.service';
import { LfDatePipe } from '../../shared/pipes';

@Component({
  selector: 'lf-profile',
  imports: [ReactiveFormsModule, LfDatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page" style="max-width:880px">
      <header class="page-header">
        <div><div class="eyebrow">Account</div><h1>Your profile</h1><p>Keep your contact details and income up to date.</p></div>
      </header>
      @if (auth.user(); as u) {
        <div class="grid grid-side-main">
          <section class="card pad" style="text-align:center">
            <div class="big-ava">{{ auth.initials() }}</div>
            <h3 class="mt-3">{{ u.fullName }}</h3>
            <div class="small muted">{{ u.email }}</div>
            <span class="badge blue plain mt-3">{{ roleLabel[u.role] }}</span>
            <div class="xs subtle mt-3">Member since {{ u.createdAt | lfDate }}</div>
          </section>
          <section class="card">
            <form class="card-body stack" [formGroup]="form" (ngSubmit)="save()" novalidate>
              <div class="field"><label for="fn">Full name</label><input id="fn" class="input" formControlName="fullName" /></div>
              <div class="form-grid">
                <div class="field"><label for="ph">Mobile</label><input id="ph" class="input" formControlName="phone" maxlength="10" inputmode="numeric" />
                  @if (form.controls.phone.invalid && form.controls.phone.touched) { <span class="error">10-digit mobile starting 6–9</span> }</div>
                <div class="field"><label for="mi">Monthly income</label>
                  <div class="input-group"><span class="prefix">₹</span><input id="mi" class="input has-prefix" type="number" formControlName="monthlyIncome" /></div></div>
              </div>
              <div class="row" style="justify-content:flex-end">
                <button class="btn primary" type="submit" [disabled]="saving() || form.pristine">@if (saving()) { <span class="spinner"></span> } Save changes</button>
              </div>
            </form>
          </section>
        </div>
      }
    </div>
  `,
  styles: `.big-ava { width: 84px; height: 84px; margin: 0 auto; border-radius: 50%; display: grid; place-items: center; font-size: 28px; font-weight: 800; color: #fff; background: linear-gradient(135deg, #5B8CFF, #1E4FD8); box-shadow: var(--lf-shadow); }`,
})
export class ProfileComponent {
  protected readonly auth = inject(AuthService);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly toast = inject(ToastService);
  protected readonly roleLabel = ROLE_LABEL;
  protected readonly saving = signal(false);

  protected readonly form = this.fb.group({
    fullName: [this.auth.user()?.fullName ?? '', Validators.required],
    phone: [this.auth.user()?.phone ?? '', Validators.pattern(/^$|^[6-9]\d{9}$/)],
    monthlyIncome: [this.auth.user()?.monthlyIncome ?? 0, [Validators.required, Validators.min(0)]],
  });

  protected save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    this.saving.set(true);
    this.auth.updateProfile({ fullName: v.fullName.trim(), phone: v.phone || null, monthlyIncome: Number(v.monthlyIncome) }).subscribe({
      next: () => {
        this.saving.set(false);
        this.form.markAsPristine();
        this.toast.success('Profile updated');
      },
      error: (err: unknown) => {
        this.saving.set(false);
        this.toast.error(apiMessage(err, 'Could not update your profile'));
      },
    });
  }
}
