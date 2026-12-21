import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { catchError, debounceTime, distinctUntilChanged, filter, of, switchMap, tap } from 'rxjs';
import { LoanService } from '../../core/api';
import { BAND_META, calculateEmi } from '../../core/format';
import { LoanDetail, LoanSummary, WhatIfResponse } from '../../core/models';
import { EmiPreviewComponent } from '../../shared/emi-preview.component';
import { InrPipe, PctPipe, TenurePipe } from '../../shared/pipes';
import { ScoreGaugeComponent } from '../../shared/score-gauge.component';
import { EmptyStateComponent } from '../../shared/ui';

/** Interactive what-if: instant client-side EMI, debounced server call for eligibility and simulated FairScore. */
@Component({
  selector: 'lf-what-if',
  imports: [RouterLink, InrPipe, PctPipe, TenurePipe, EmiPreviewComponent, ScoreGaugeComponent, EmptyStateComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './what-if.component.html',
  styles: `
    .sim { display: grid; grid-template-columns: minmax(0, 1fr) 380px; gap: 20px; align-items: start; }
    .control { padding: 22px 24px; border-bottom: 1px solid var(--lf-border); }
    .control:last-child { border-bottom: 0; }
    .control-head { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; margin-bottom: 14px; }
    .control-head .val { font-size: var(--lf-text-xl); font-weight: 800; letter-spacing: -0.02em; color: var(--lf-primary); font-variant-numeric: tabular-nums; }
    .control-head .was { font-size: var(--lf-text-xs); color: var(--lf-text-3); }
    .ticks { display: flex; justify-content: space-between; font-size: 11px; color: var(--lf-text-3); margin-top: 6px; }
    .result { padding: 24px; display: flex; flex-direction: column; align-items: center; gap: 12px; text-align: center; }
    .delta { font-weight: 700; font-size: var(--lf-text-sm); padding: 4px 12px; border-radius: 999px; background: var(--lf-surface-3); }
    .delta.up { background: var(--lf-emerald-50); color: var(--lf-emerald-700); }
    .delta.down { background: var(--lf-red-50); color: var(--lf-red-700); }
    .verdict { width: 100%; padding: 14px; border-radius: 12px; display: flex; gap: 10px; align-items: center; justify-content: center; font-weight: 700; transition: background var(--lf-dur), color var(--lf-dur); }
    .verdict.ok { background: var(--lf-emerald-50); color: var(--lf-emerald-700); }
    .verdict.no { background: var(--lf-red-50); color: var(--lf-red-700); }
    .compare { width: 100%; display: grid; grid-template-columns: 1fr auto 1fr; gap: 8px; align-items: center; font-size: var(--lf-text-sm); }
    .compare .col { padding: 10px; border-radius: 10px; background: var(--lf-surface-2); }
    .compare .lbl { font-size: 11px; color: var(--lf-text-3); }
    .updating { position: absolute; top: 14px; right: 14px; color: var(--lf-text-3); }
    @media (max-width: 1100px) { .sim { grid-template-columns: minmax(0, 1fr); } }
  `,
})
export class WhatIfComponent {
  private readonly loans = inject(LoanService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  protected readonly apps = signal<LoanSummary[]>([]);
  protected readonly detail = signal<LoanDetail | null>(null);
  protected readonly loading = signal(true);
  protected readonly amount = signal(0);
  protected readonly tenure = signal(12);
  protected readonly coIncome = signal(0);
  protected readonly result = signal<WhatIfResponse | null>(null);
  protected readonly updating = signal(false);

  protected readonly product = computed(() => this.detail()?.product ?? null);
  protected readonly rate = computed(() => this.detail()?.interestRate ?? 10);
  protected readonly emi = computed(() => calculateEmi(this.amount(), this.rate(), this.tenure()));
  protected readonly baseIncome = computed(() => {
    const d = this.detail();
    return d?.fairScore?.signals?.averageMonthlyIncome ?? d?.applicant.monthlyIncome ?? 0;
  });
  protected readonly income = computed(() => this.baseIncome() + this.coIncome());
  protected readonly changed = computed(() => {
    const d = this.detail();
    return !!d && (d.amount !== this.amount() || d.tenureMonths !== this.tenure() || (d.coApplicantIncome ?? 0) !== this.coIncome());
  });
  protected readonly fills = computed(() => {
    const p = this.product();
    if (!p) return { a: '50%', t: '50%' };
    const pct = (v: number, min: number, max: number) => `${((v - min) / Math.max(1, max - min)) * 100}%`;
    return { a: pct(this.amount(), p.minAmount, p.maxAmount), t: pct(this.tenure(), p.minTenureMonths, p.maxTenureMonths) };
  });

  constructor() {
    this.loans.mine({ size: 50, sort: 'createdAt,desc' }).subscribe({
      next: (page) => {
        this.apps.set(page.content);
        const requested = Number(this.route.snapshot.queryParamMap.get('app'));
        const initial =
          page.content.find((a) => a.id === requested) ?? page.content.find((a) => a.fairScore !== null) ?? page.content[0];
        if (initial) this.load(initial.id);
        else this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });

    toObservable(computed(() => ({ id: this.detail()?.id, amount: this.amount(), tenure: this.tenure(), co: this.coIncome() })))
      .pipe(
        filter((q) => !!q.id && q.amount >= 1000 && q.tenure >= 1),
        debounceTime(350),
        distinctUntilChanged((a, b) => JSON.stringify(a) === JSON.stringify(b)),
        tap(() => this.updating.set(true)),
        switchMap((q) =>
          this.loans
            .whatIf({ applicationId: q.id!, amount: q.amount, tenureMonths: q.tenure, coApplicantIncome: q.co })
            .pipe(catchError(() => of(null))),
        ),
        takeUntilDestroyed(),
      )
      .subscribe((r) => {
        this.updating.set(false);
        if (r) this.result.set(r);
      });
  }

  protected load(id: number): void {
    this.loading.set(true);
    void this.router.navigate([], { queryParams: { app: id }, replaceUrl: true });
    this.loans.get(id).subscribe({
      next: (d) => {
        this.detail.set(d);
        this.reset(d);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  protected reset(d = this.detail()): void {
    if (!d) return;
    this.amount.set(d.amount);
    this.tenure.set(d.tenureMonths);
    this.coIncome.set(d.coApplicantIncome ?? 0);
  }

  protected setAmount(v: number): void {
    const p = this.product();
    this.amount.set(p ? Math.min(p.maxAmount, Math.max(p.minAmount, v)) : v);
  }

  protected setTenure(v: number): void {
    const p = this.product();
    this.tenure.set(p ? Math.min(p.maxTenureMonths, Math.max(p.minTenureMonths, v)) : v);
  }

  protected bandColor(): string {
    const b = this.result()?.band;
    return b ? BAND_META[b].color : 'var(--lf-text-2)';
  }

  protected applyThis(): void {
    void this.router.navigate(['/apply'], {
      queryParams: {
        productId: this.product()?.id,
        amount: this.amount(),
        tenure: this.tenure(),
        coApplicantIncome: this.coIncome() || null,
      },
    });
  }
}
