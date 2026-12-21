import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { LoanService } from '../../core/api';
import { PathToYes, PathToYesOption } from '../../core/models';
import { BandBadgeComponent } from '../../shared/badges';
import { InrPipe, PctPipe, TenurePipe } from '../../shared/pipes';

const OPTION_ICON: Record<string, string> = {
  MAX_AMOUNT: 'savings',
  MIN_TENURE: 'date_range',
  CO_APPLICANT: 'group_add',
};

/** "Path to Yes": the three concrete changes that would make this application affordable. */
@Component({
  selector: 'lf-path-to-yes',
  imports: [RouterLink, InrPipe, PctPipe, TenurePipe, BandBadgeComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (loading()) {
      <div class="grid grid-3">
        @for (i of [1, 2, 3]; track i) { <div class="skeleton block"></div> }
      </div>
    } @else if (data(); as d) {
      @if (d.currentlyEligible) {
        <div class="alert success">
          <span class="icon filled">verified</span>
          <div>
            <div class="alert-title">You're already within the affordability limit</div>
            EMI of {{ d.currentEmi | inr }} is within {{ d.maxAllowedEmi | inr }}, which is 50% of your
            {{ d.monthlyIncome | inr }} monthly income. No changes needed.
          </div>
        </div>
      } @else {
        <div class="ptys-head">
          <div>
            <p class="small muted">
              Today's EMI is <strong class="danger-text">{{ d.currentEmi | inr }}</strong>, but the most we can approve is
              <strong>{{ d.maxAllowedEmi | inr }}</strong> (50% of {{ d.monthlyIncome | inr }}). Any one of these gets you there:
            </p>
          </div>
        </div>
        <div class="options stagger">
          @for (o of d.options; track o.type; let i = $index) {
            <article class="option card" [class.best]="i === best()" [class.unavailable]="!o.available">
              @if (i === best()) { <span class="best-tag">Best fit</span> }
              <span class="icon-chip lg" [class.green]="o.available"><span class="icon">{{ icon(o) }}</span></span>
              <h3>{{ o.title }}</h3>
              <p class="small muted">{{ o.description }}</p>
              @if (o.available) {
                <div class="big tnum">
                  @switch (o.type) {
                    @case ('MAX_AMOUNT') { {{ o.amount | inr }} }
                    @case ('MIN_TENURE') { {{ o.tenureMonths | tenure }} }
                    @case ('CO_APPLICANT') { {{ coDelta(o) | inr }}<span class="per">/mo co-applicant</span> }
                  }
                </div>
                <dl class="kv">
                  <dt>New EMI</dt><dd>{{ o.emi | inr }}</dd>
                  <dt>EMI / income</dt><dd [class.success-text]="o.eligible">{{ o.emiToIncomeRatio | pct }}</dd>
                  @if (o.estimatedScore !== null) {
                    <dt>Est. FairScore</dt><dd><lf-band-badge [band]="o.estimatedBand" [score]="o.estimatedScore" /></dd>
                  }
                </dl>
                @if (applyEnabled()) {
                  <button class="btn primary block mt-4" (click)="applyWith(o)"><span class="icon sm">check</span> Apply with this</button>
                }
              } @else {
                <div class="small warning-text mt-2"><span class="icon sm" style="vertical-align:-4px">info</span> Not possible for this product</div>
              }
            </article>
          }
        </div>
        <div class="row mt-4 wrap">
          <span class="xs subtle">Estimates use the same FairScore model and the 50% EMI-to-income rule an officer applies.</span>
          <span class="grow"></span>
          <a class="btn ghost sm" routerLink="/what-if" [queryParams]="{ app: applicationId() }"><span class="icon sm">tune</span> Fine-tune in the simulator</a>
        </div>
      }
    } @else if (error()) {
      <div class="alert danger"><span class="icon filled">error</span><div>{{ error() }}</div></div>
    }
  `,
  styles: `
    .options { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 14px; margin-top: 14px; }
    .option { position: relative; padding: 20px; display: flex; flex-direction: column; gap: 6px; box-shadow: none; transition: transform var(--lf-dur), box-shadow var(--lf-dur), border-color var(--lf-dur); }
    .option:hover:not(.unavailable) { transform: translateY(-3px); box-shadow: var(--lf-shadow); }
    .option.best { border-color: var(--lf-emerald-500); box-shadow: 0 0 0 3px rgba(16,185,129,.15); }
    .option.unavailable { opacity: .7; background: var(--lf-surface-2); }
    .option h3 { margin-top: 8px; }
    .best-tag { position: absolute; top: -10px; right: 14px; background: var(--lf-emerald-600); color: #fff; font-size: 11px; font-weight: 700; padding: 3px 10px; border-radius: 999px; }
    .big { font-size: var(--lf-text-2xl); font-weight: 800; letter-spacing: -0.02em; margin: 8px 0 6px; color: var(--lf-text); }
    .per { font-size: var(--lf-text-sm); font-weight: 600; color: var(--lf-text-3); }
    .kv { margin-top: 4px; }
    @media (max-width: 1100px) { .options { grid-template-columns: minmax(0, 1fr); } }
  `,
})
export class PathToYesComponent {
  readonly applicationId = input.required<number>();
  readonly productId = input<number | null>(null);
  readonly applyEnabled = input(true);

  private readonly loans = inject(LoanService);
  private readonly router = inject(Router);

  protected readonly data = signal<PathToYes | null>(null);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);

  /** Smallest change wins: prefer the option with the best estimated score, then lowest EMI ratio. */
  protected readonly best = computed(() => {
    const opts = this.data()?.options ?? [];
    let bestIdx = -1;
    let bestKey = -Infinity;
    opts.forEach((o, i) => {
      if (!o.available || !o.eligible) return;
      const key = (o.estimatedScore ?? 0) * 10 - (o.emiToIncomeRatio ?? 1);
      if (key > bestKey) {
        bestKey = key;
        bestIdx = i;
      }
    });
    return bestIdx;
  });

  constructor() {
    effect(() => {
      const id = this.applicationId();
      this.loading.set(true);
      this.loans.pathToYes(id).subscribe({
        next: (d) => {
          this.data.set(d);
          this.loading.set(false);
        },
        error: () => {
          this.error.set('Could not compute options for this application.');
          this.loading.set(false);
        },
      });
    });
  }

  protected icon(o: PathToYesOption): string {
    return OPTION_ICON[o.type] ?? 'lightbulb';
  }

  protected coDelta(o: PathToYesOption): number {
    return o.coApplicantIncome ?? 0;
  }

  protected applyWith(o: PathToYesOption): void {
    void this.router.navigate(['/apply'], {
      queryParams: {
        productId: this.productId(),
        amount: o.amount,
        tenure: o.tenureMonths,
        coApplicantIncome: o.coApplicantIncome || null,
      },
    });
  }
}
