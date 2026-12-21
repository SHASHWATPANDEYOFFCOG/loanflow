import { ChangeDetectionStrategy, Component } from '@angular/core';

@Component({
  selector: 'lf-brand-panel',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['./auth-layout.scss'],
  styles: [`:host { display: flex; } .brand-panel { flex: 1; min-width: 0; }`],
  template: `
    <div class="brand-panel">
    <div class="logo-row">
      <span class="logo" aria-hidden="true">
        <svg viewBox="0 0 64 64"><path d="M18 16v32h22" fill="none" stroke="#fff" stroke-width="6" stroke-linecap="round" stroke-linejoin="round"/><path d="M30 34l6-6 5 5 8-9" fill="none" stroke="#34D399" stroke-width="5" stroke-linecap="round" stroke-linejoin="round"/></svg>
      </span>
      LoanFlow
    </div>
    <div class="pitch">
      <h1>Credit that sees <em>how you actually earn.</em></h1>
      <p>
        LoanFlow reads six months of cash flow, not just a bureau number, so gig workers, freelancers and
        first-time borrowers get a fair, explainable decision.
      </p>
      <ul class="points">
        <li><span class="icon filled">insights</span><span><strong>FairScore</strong> explains every point, in plain language.</span></li>
        <li><span class="icon filled">route</span><span><strong>Path to Yes</strong> shows exactly what would get you approved.</span></li>
        <li><span class="icon filled">timer</span><span>Tracked SLAs mean <strong>decisions in hours</strong>, not weeks.</span></li>
      </ul>
    </div>
    <div class="score-float">
      <div>
        <div class="big">780</div>
        <div class="lbl">Gig worker · 6 months of Swiggy payouts</div>
      </div>
      <span class="tag">GOOD · Approved</span>
    </div>
    <div class="foot">Never uses gender, religion, caste, age or location.</div>
    </div>
  `,
})
export class BrandPanelComponent {}
