import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Subject, debounceTime } from 'rxjs';
import { AdminApi } from '../../core/api';
import { AuthService } from '../../core/auth.service';
import { ROLE_LABEL } from '../../core/format';
import { apiMessage } from '../../core/interceptors';
import { PageResponse, Role, User } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { InrPipe, LfDatePipe } from '../../shared/pipes';

@Component({
  selector: 'lf-users',
  imports: [ReactiveFormsModule, InrPipe, LfDatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page">
      <header class="page-header">
        <div>
          <div class="eyebrow">Administration</div>
          <h1>Users &amp; roles</h1>
          <p>Create staff accounts, change roles and disable access. You can't change your own role or disable yourself.</p>
        </div>
        <div class="actions"><button class="btn primary" (click)="creating.set(!creating())"><span class="icon sm">person_add</span> Add staff</button></div>
      </header>

      @if (creating()) {
        <section class="card mb-4 animate-in">
          <form class="card-body" [formGroup]="form" (ngSubmit)="create()" novalidate>
            <div class="form-grid" style="grid-template-columns: repeat(4, minmax(0, 1fr)); align-items: end">
              <div class="field"><label for="sn">Full name</label><input id="sn" class="input" formControlName="fullName" /></div>
              <div class="field"><label for="se">Email</label><input id="se" class="input" type="email" formControlName="email" /></div>
              <div class="field"><label for="sp">Temporary password</label><input id="sp" class="input" type="text" formControlName="password" /></div>
              <div class="field"><label for="sr">Role</label>
                <select id="sr" class="select" formControlName="role">
                  @for (r of staffRoles; track r) { <option [value]="r">{{ roleLabel[r] }}</option> }
                </select></div>
            </div>
            @if (error()) { <div class="alert danger mt-4"><span class="icon filled">error</span><div>{{ error() }}</div></div> }
            <div class="row mt-4" style="justify-content:flex-end">
              <button type="button" class="btn ghost" (click)="creating.set(false)">Cancel</button>
              <button class="btn primary" type="submit" [disabled]="saving()">@if (saving()) { <span class="spinner"></span> } Create account</button>
            </div>
          </form>
        </section>
      }

      <section class="card">
        <div class="toolbar">
          <div class="search"><span class="icon sm">search</span><input class="input" placeholder="Search name or email" (input)="search$.next($any($event.target).value)" aria-label="Search users" /></div>
          <select class="select" (change)="setRole($any($event.target).value)" aria-label="Filter by role">
            <option value="">All roles</option>
            @for (r of allRoles; track r) { <option [value]="r">{{ roleLabel[r] }}</option> }
          </select>
        </div>
        <div class="table-wrap">
          <table class="table">
            <thead><tr><th>User</th><th>Role</th><th class="hide-sm">Income</th><th class="hide-sm">Joined</th><th>Access</th></tr></thead>
            <tbody>
              @for (u of page()?.content ?? []; track u.id) {
                <tr [style.opacity]="u.enabled ? 1 : 0.6">
                  <td><div class="cell-title">{{ u.fullName }} @if (u.id === me()) { <span class="badge blue plain">You</span> }</div><div class="cell-sub">{{ u.email }}</div></td>
                  <td>
                    <select class="select" style="height:34px;width:auto" [value]="u.role" (change)="changeRole(u, $any($event.target).value)" [disabled]="u.id === me()" [attr.aria-label]="'Role for ' + u.fullName">
                      @for (r of allRoles; track r) { <option [value]="r" [selected]="u.role === r">{{ roleLabel[r] }}</option> }
                    </select>
                  </td>
                  <td class="hide-sm tnum small">{{ u.role === 'APPLICANT' ? (u.monthlyIncome | inr) : '—' }}</td>
                  <td class="hide-sm small muted">{{ u.createdAt | lfDate }}</td>
                  <td>
                    <label class="switch" [class.disabled]="u.id === me()">
                      <input type="checkbox" [checked]="u.enabled" (change)="toggle(u, $any($event.target).checked)" [disabled]="u.id === me()" [attr.aria-label]="(u.enabled ? 'Disable ' : 'Enable ') + u.fullName" />
                      <span class="track"><span class="thumb"></span></span>
                      <span class="small">{{ u.enabled ? 'Enabled' : 'Disabled' }}</span>
                    </label>
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>
        @if (page(); as p) {
          <div class="pager">
            <span>{{ p.totalElements }} users</span>
            <div class="pager-actions">
              <button class="btn sm icon-only" [disabled]="p.page === 0" (click)="go(p.page - 1)" aria-label="Previous"><span class="icon sm">chevron_left</span></button>
              <span class="small">{{ p.page + 1 }} / {{ p.totalPages || 1 }}</span>
              <button class="btn sm icon-only" [disabled]="p.page + 1 >= p.totalPages" (click)="go(p.page + 1)" aria-label="Next"><span class="icon sm">chevron_right</span></button>
            </div>
          </div>
        }
      </section>
    </div>
  `,
  styles: `
    .switch { display: inline-flex; align-items: center; gap: 8px; cursor: pointer; }
    .switch input { position: absolute; opacity: 0; width: 0; height: 0; }
    .switch .track { width: 36px; height: 20px; border-radius: 999px; background: var(--lf-border-strong); position: relative; transition: background var(--lf-dur-fast); }
    .switch .thumb { position: absolute; top: 2px; left: 2px; width: 16px; height: 16px; border-radius: 50%; background: #fff; box-shadow: var(--lf-shadow-sm); transition: transform var(--lf-dur) var(--lf-ease); }
    .switch input:checked + .track { background: var(--lf-emerald-500); }
    .switch input:checked + .track .thumb { transform: translateX(16px); }
    .switch input:focus-visible + .track { box-shadow: var(--lf-ring); }
    .switch.disabled { cursor: not-allowed; opacity: .6; }
    @media (max-width: 900px) { .form-grid { grid-template-columns: minmax(0, 1fr) !important; } }
  `,
})
export class UsersComponent {
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly auth = inject(AuthService);

  protected readonly roleLabel = ROLE_LABEL;
  protected readonly allRoles: Role[] = ['APPLICANT', 'LOAN_OFFICER', 'MANAGER', 'ADMIN'];
  protected readonly staffRoles: Role[] = ['LOAN_OFFICER', 'MANAGER', 'ADMIN'];
  protected readonly page = signal<PageResponse<User> | null>(null);
  protected readonly creating = signal(false);
  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly me = () => this.auth.user()?.id;
  protected readonly search$ = new Subject<string>();
  private q = '';
  private role: Role | null = null;
  private pageIndex = 0;

  protected readonly form = this.fb.group({
    fullName: ['', Validators.required],
    email: ['', [Validators.required, Validators.email]],
    password: ['Welcome@123', [Validators.required, Validators.minLength(8)]],
    role: ['LOAN_OFFICER' as Role, Validators.required],
  });

  constructor() {
    this.search$.pipe(debounceTime(300), takeUntilDestroyed()).subscribe((q) => {
      this.q = q.trim();
      this.pageIndex = 0;
      this.load();
    });
    this.load();
  }

  private load(): void {
    this.api.users({ q: this.q || undefined, role: this.role, page: this.pageIndex, size: 15 }).subscribe((p) => this.page.set(p));
  }

  protected setRole(r: string): void {
    this.role = (r || null) as Role | null;
    this.pageIndex = 0;
    this.load();
  }

  protected go(p: number): void {
    this.pageIndex = p;
    this.load();
  }

  protected create(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.error.set('Fill in all fields. Password needs at least 8 characters.');
      return;
    }
    this.saving.set(true);
    this.error.set(null);
    this.api.createStaff(this.form.getRawValue()).subscribe({
      next: (u) => {
        this.saving.set(false);
        this.creating.set(false);
        this.form.reset();
        this.toast.success(`${u.fullName} added as ${ROLE_LABEL[u.role]}`);
        this.load();
      },
      error: (err: unknown) => {
        this.saving.set(false);
        this.error.set(apiMessage(err, 'Could not create the account'));
      },
    });
  }

  protected changeRole(u: User, role: Role): void {
    this.api.changeRole(u.id, role).subscribe({
      next: (updated) => {
        this.toast.success(`${updated.fullName} is now ${ROLE_LABEL[updated.role]}`);
        this.load();
      },
      error: (err: unknown) => {
        this.toast.error(apiMessage(err, 'Could not change role'));
        this.load();
      },
    });
  }

  protected toggle(u: User, enabled: boolean): void {
    this.api.setEnabled(u.id, enabled).subscribe({
      next: (updated) => {
        this.toast.success(`${updated.fullName} ${updated.enabled ? 'enabled' : 'disabled'}`);
        this.load();
      },
      error: (err: unknown) => {
        this.toast.error(apiMessage(err, 'Could not update access'));
        this.load();
      },
    });
  }
}
