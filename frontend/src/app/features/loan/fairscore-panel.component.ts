import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core';
import { BAND_META, humanize } from '../../core/format';
import { FairScore } from '../../core/models';
import { FactorListComponent } from '../../shared/factor-list.component';
import { InrPipe, LfDateTimePipe, PctPipe } from '../../shared/pipes';
import { ScoreGaugeComponent } from '../../shared/score-gauge.component';
import { CashflowChartComponent } from '../../shared/ui';

/** Full FairScore explanation: gauge, factor breakdown, cash-flow signals and the fairness statement. */
@Component({
  selector: 'lf-fairscore-panel',
  imports: [ScoreGaugeComponent, FactorListComponent, CashflowChartComponent, InrPipe, PctPipe, LfDateTimePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let fs = score();
    <div class="fs-grid">
      <section class="card pad score-card">
        <lf-score-gauge [score]="fs.score" [band]="fs.band" [size]="audience() === 'staff' ? 220 : 260" />
        <p class="summary">{{ fs.summary }}</p>
        <div class="rec" [class]="'rec ' + fs.recommendation.toLowerCase()">
          <span class="icon sm filled">{{ fs.recommendation === 'APPROVE' ? 'thumb_up' : fs.recommendation === 'REVIEW' ? 'rule' : 'warning' }}</span>
          Model suggests: <strong>{{ recLabel() }}</strong>
        </div>
        <div class="bands">
          @for (b of bands; track b.key) {
            <div class="band-row" [class.current]="b.key === fs.band">
              <span class="sw" [style.background]="b.color"></span>{{ b.label }}<span class="grow"></span><span class="tnum subtle">{{ b.range }}</span>
            </div>
          }
        </div>
        <div class="meta xs subtle">
          <div>Model <span class="mono">{{ fs.modelVersion }}</span> · {{ fs.computedAt | lfDateTime }}</div>
          <div class="truncate" [attr.title]="fs.inputHash">Input hash <span class="mono">{{ fs.inputHash.slice(0, 16) }}…</span></div>
        </div>
      </section>

      <section class="card">
        <div class="card-header">
          <div>
            <h2>What moved your score</h2>
            <div class="card-sub">Starts at {{ fs.neutralScore }}. Each factor adds or removes points.</div>
          </div>
          <div class="segmented">
            <button [class.active]="view() === 'all'" (click)="view.set('all')">All</button>
            <button [class.active]="view() === 'pos'" (click)="view.set('pos')">Helping</button>
            <button [class.active]="view() === 'neg'" (click)="view.set('neg')">Hurting</button>
          </div>
        </div>
        <div class="card-body">
          <lf-factor-list [factors]="visibleFactors()" />
          @if (visibleFactors().length === 0) {
            <p class="small muted">No factors in this group. 🎉</p>
          }
        </div>
      </section>
    </div>

    @if (fs.signals; as s) {
      <div class="fs-grid2 mt-6">
        <section class="card">
          <div class="card-header"><div><h2>Six months of cash flow</h2><div class="card-sub">Income vs spend per month, from the statement</div></div></div>
          <div class="card-body"><lf-cashflow-chart [months]="s.months" /></div>
        </section>
        <section class="card">
          <div class="card-header"><h2>Key signals</h2></div>
          <div class="card-body">
            <dl class="kv">
              <dt>Avg. monthly income</dt><dd>{{ s.averageMonthlyIncome | inr }}</dd>
              <dt>Avg. monthly spend</dt><dd>{{ s.averageMonthlySpend | inr }}</dd>
              <dt>Income variability</dt><dd>{{ s.incomeCoefficientOfVariation | pct }}</dd>
              <dt>Months with income</dt><dd>{{ s.incomeMonths }} / {{ s.observedMonths }}</dd>
              <dt>Bills paid on time</dt><dd>{{ s.billPaymentMonths }} / {{ s.observedMonths }} months</dd>
              <dt>Savings ratio</dt><dd>{{ s.savingsRatio | pct }}</dd>
              <dt>Existing EMIs</dt><dd>{{ s.averageMonthlyExistingEmi | inr }} ({{ s.existingEmiBurden | pct }})</dd>
              <dt>Payment bounces</dt><dd [class.danger-text]="s.bounceCount > 0">{{ s.bounceCount }}</dd>
              <dt>Betting / risky spend</dt><dd [class.danger-text]="s.riskySpendRatio > 0.02">{{ s.riskySpendRatio | pct: 1 }}</dd>
            </dl>
          </div>
        </section>
      </div>
    }

    <section class="fair card mt-6">
      <span class="icon-chip lg green"><span class="icon">balance</span></span>
      <div class="grow">
        <h3>Fair by design</h3>
        <p class="small muted">
          FairScore is computed only from how money moves through the account. These attributes are never collected
          or used, and an automated test fails the build if any scoring code references them:
        </p>
        <div class="row wrap mt-2">
          @for (a of fs.excludedAttributes; track a) {
            <span class="badge plain"><span class="icon sm" style="font-size:14px">block</span>{{ humanize(a) }}</span>
          }
        </div>
      </div>
    </section>
  `,
  styles: `
    .fs-grid { display: grid; grid-template-columns: 340px minmax(0, 1fr); gap: 20px; align-items: start; }
    .fs-grid2 { display: grid; grid-template-columns: minmax(0, 1.4fr) minmax(0, 1fr); gap: 20px; align-items: start; }
    .score-card { display: flex; flex-direction: column; align-items: center; text-align: center; gap: 14px; }
    .summary { font-size: var(--lf-text-sm); color: var(--lf-text-2); }
    .rec { display: inline-flex; gap: 6px; align-items: center; padding: 6px 12px; border-radius: 999px; font-size: var(--lf-text-sm); }
    .rec.approve { background: var(--lf-emerald-50); color: var(--lf-emerald-700); }
    .rec.review { background: var(--lf-amber-50); color: var(--lf-amber-700); }
    .rec.decline { background: var(--lf-red-50); color: var(--lf-red-700); }
    .bands { width: 100%; display: grid; gap: 4px; text-align: left; }
    .band-row { display: flex; align-items: center; gap: 8px; font-size: var(--lf-text-xs); padding: 6px 10px; border-radius: 8px; color: var(--lf-text-2); }
    .band-row.current { background: var(--lf-surface-3); color: var(--lf-text); font-weight: 700; }
    .sw { width: 10px; height: 10px; border-radius: 3px; }
    .meta { width: 100%; border-top: 1px solid var(--lf-border); padding-top: 12px; display: grid; gap: 2px; }
    .fair { display: flex; gap: 16px; padding: 20px 24px; background: linear-gradient(90deg, var(--lf-emerald-50), var(--lf-surface)); }
    @media (max-width: 1100px) { .fs-grid, .fs-grid2 { grid-template-columns: minmax(0, 1fr); } }
  `,
})
export class FairScorePanelComponent {
  readonly score = input.required<FairScore>();
  readonly audience = input<'applicant' | 'staff'>('applicant');

  protected readonly humanize = humanize;
  protected readonly view = signal<'all' | 'pos' | 'neg'>('all');
  protected readonly bands = (Object.keys(BAND_META) as (keyof typeof BAND_META)[]).map((key) => ({ key, ...BAND_META[key] }));

  protected readonly visibleFactors = computed(() => {
    const f = this.score().factors;
    const v = this.view();
    return v === 'all' ? f : f.filter((x) => x.impact === (v === 'pos' ? 'POSITIVE' : 'NEGATIVE'));
  });

  protected readonly recLabel = computed(() => {
    const r = this.score().recommendation;
    return r === 'APPROVE' ? 'Approve' : r === 'REVIEW' ? 'Review manually' : 'Decline or restructure';
  });
}
