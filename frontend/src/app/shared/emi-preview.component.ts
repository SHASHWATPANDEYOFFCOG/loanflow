import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { calculateEmi, round2 } from '../core/format';
import { InrPipe, PctPipe } from './pipes';

/**
 * Live EMI preview computed on the client (same reducing-balance formula as the server),
 * with the EMI-to-income ratio checked against the 50% eligibility rule.
 */
@Component({
  selector: 'lf-emi-preview',
  imports: [InrPipe, PctPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="emi" [class.compact]="compact()">
      <div class="emi-main">
        <span class="label">Monthly EMI</span>
        <span class="value tnum" data-testid="emi-value">{{ emi() | inr }}</span>
        <span class="sub">at {{ rate() }}% p.a. for {{ tenure() }} months</span>
      </div>
      <div class="emi-split">
        <div>
          <span class="label">Principal</span>
          <span class="tnum strong">{{ amount() | inr }}</span>
        </div>
        <div>
          <span class="label">Total interest</span>
          <span class="tnum strong" data-testid="emi-interest">{{ totalInterest() | inr }}</span>
        </div>
        <div>
          <span class="label">Total payable</span>
          <span class="tnum strong">{{ totalPayment() | inr }}</span>
        </div>
      </div>
      <div class="bar" aria-hidden="true">
        <span class="p" [style.width.%]="principalShare()"></span>
        <span class="i" [style.width.%]="100 - principalShare()"></span>
      </div>
      @if (income() && income()! > 0) {
        <div class="ratio" [class.bad]="!eligible()" data-testid="emi-ratio">
          <span class="icon sm filled">{{ eligible() ? 'check_circle' : 'error' }}</span>
          <span>
            EMI is <strong>{{ ratio() | pct }}</strong> of your monthly income
            {{ eligible() ? '— within the 50% limit' : '— above the 50% limit' }}
          </span>
        </div>
      }
    </div>
  `,
  styles: `
    .emi { display: flex; flex-direction: column; gap: 16px; }
    .emi-main { display: flex; flex-direction: column; gap: 2px; }
    .label { font-size: var(--lf-text-xs); color: var(--lf-text-3); font-weight: 500; display: block; }
    .value { font-size: var(--lf-text-3xl); font-weight: 800; letter-spacing: -0.03em; line-height: 1.1; color: var(--lf-text); }
    .compact .value { font-size: var(--lf-text-2xl); }
    .sub { font-size: var(--lf-text-sm); color: var(--lf-text-2); }
    .emi-split { display: grid; grid-template-columns: repeat(3, 1fr); gap: 12px; font-size: var(--lf-text-sm); }
    .bar { display: flex; height: 8px; border-radius: 999px; overflow: hidden; background: var(--lf-surface-3); }
    .bar .p { background: var(--lf-blue-600); transition: width var(--lf-dur-slow) var(--lf-ease); }
    .bar .i { background: var(--lf-amber-500); transition: width var(--lf-dur-slow) var(--lf-ease); }
    .ratio { display: flex; gap: 8px; align-items: flex-start; font-size: var(--lf-text-sm); padding: 10px 12px; border-radius: 10px; background: var(--lf-emerald-50); color: var(--lf-emerald-700); }
    .ratio.bad { background: var(--lf-red-50); color: var(--lf-red-700); }
  `,
})
export class EmiPreviewComponent {
  readonly amount = input.required<number>();
  readonly rate = input.required<number>();
  readonly tenure = input.required<number>();
  readonly income = input<number | null>(null);
  readonly compact = input(false);

  readonly emi = computed(() => calculateEmi(this.amount(), this.rate(), this.tenure()));
  readonly totalPayment = computed(() => round2(this.emi() * this.tenure()));
  readonly totalInterest = computed(() => round2(Math.max(0, this.totalPayment() - this.amount())));
  readonly principalShare = computed(() =>
    this.totalPayment() > 0 ? Math.round((this.amount() / this.totalPayment()) * 100) : 100,
  );
  readonly ratio = computed(() => {
    const income = this.income();
    return income && income > 0 ? this.emi() / income : null;
  });
  readonly eligible = computed(() => {
    const r = this.ratio();
    return r === null || r <= 0.5;
  });
}
