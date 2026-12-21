import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { MonthlyCashFlow } from '../core/models';
import { formatInrCompact } from '../core/format';

@Component({
  selector: 'lf-empty',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="empty animate-in">
      <div class="empty-icon"><span class="icon">{{ icon() }}</span></div>
      <h3>{{ title() }}</h3>
      @if (message()) {
        <p>{{ message() }}</p>
      }
      <ng-content />
    </div>
  `,
})
export class EmptyStateComponent {
  readonly icon = input('inbox');
  readonly title = input.required<string>();
  readonly message = input<string | null>(null);
}

@Component({
  selector: 'lf-skeleton',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="card pad" aria-busy="true" aria-label="Loading">
      <div class="skeleton title"></div>
      @for (l of lineArray(); track $index) {
        <div class="skeleton line" [style.width.%]="90 - ($index % 3) * 18"></div>
      }
    </div>
  `,
})
export class SkeletonComponent {
  readonly lines = input(4);
  protected readonly lineArray = computed(() => Array.from({ length: this.lines() }));
}

/** Six-month income vs spend bars from the statement's cash-flow signals. */
@Component({
  selector: 'lf-cashflow-chart',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="chart" role="img" aria-label="Monthly income and spend">
      @for (m of bars(); track m.month) {
        <div class="col" [attr.title]="m.title">
          <div class="bars">
            <span class="b income" [style.height.%]="m.incomePct"></span>
            <span class="b spend" [style.height.%]="m.spendPct"></span>
          </div>
          <div class="flags">
            @if (m.bounces > 0) {
              <span class="flag red" [attr.title]="m.bounces + ' bounce(s)'">{{ m.bounces }}↯</span>
            }
            @if (!m.billsPaid) {
              <span class="flag amber" title="No bill payment found this month">!</span>
            }
          </div>
          <span class="lbl">{{ m.label }}</span>
        </div>
      }
    </div>
    <div class="legend">
      <span><i class="income"></i>Income</span>
      <span><i class="spend"></i>Spend</span>
      <span class="subtle">↯ bounce · ! missed bills</span>
    </div>
  `,
  styles: `
    .chart { display: grid; grid-auto-flow: column; grid-auto-columns: 1fr; gap: 10px; height: 180px; align-items: end; }
    .col { display: flex; flex-direction: column; align-items: center; height: 100%; gap: 6px; }
    .bars { flex: 1; width: 100%; display: flex; align-items: flex-end; justify-content: center; gap: 4px; border-bottom: 1px solid var(--lf-border); }
    .b { width: min(18px, 40%); border-radius: 5px 5px 2px 2px; min-height: 2px; animation: grow 700ms var(--lf-ease) both; transform-origin: bottom; }
    .income { background: var(--lf-blue-600); }
    .spend { background: #A9BCEB; }
    .lbl { font-size: 11px; color: var(--lf-text-3); }
    .flags { height: 16px; display: flex; gap: 3px; }
    .flag { font-size: 10px; font-weight: 700; padding: 0 5px; border-radius: 999px; line-height: 16px; }
    .flag.red { background: var(--lf-red-100); color: var(--lf-red-700); }
    .flag.amber { background: var(--lf-amber-100); color: var(--lf-amber-700); }
    .legend { display: flex; gap: 16px; margin-top: 12px; font-size: var(--lf-text-xs); color: var(--lf-text-2); flex-wrap: wrap; }
    .legend i { display: inline-block; width: 10px; height: 10px; border-radius: 3px; margin-right: 6px; vertical-align: -1px; }
    @keyframes grow { from { transform: scaleY(0); } }
  `,
})
export class CashflowChartComponent {
  readonly months = input.required<MonthlyCashFlow[]>();

  protected readonly bars = computed(() => {
    const months = this.months();
    const max = Math.max(1, ...months.flatMap((m) => [m.income, m.spend]));
    return months.map((m) => {
      const [y, mo] = m.month.split('-').map(Number);
      const label = new Date(y!, (mo ?? 1) - 1, 1).toLocaleString('en-IN', { month: 'short' });
      return {
        ...m,
        label,
        incomePct: (m.income / max) * 100,
        spendPct: (m.spend / max) * 100,
        title: `${label}: income ${formatInrCompact(m.income)}, spend ${formatInrCompact(m.spend)}`,
      };
    });
  });
}
