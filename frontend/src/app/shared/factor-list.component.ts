import { DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { Factor } from '../core/models';

/** FairScore factor breakdown: diverging bars around the neutral line, with the plain-language reason. */
@Component({
  selector: 'lf-factor-list',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ul class="factors stagger">
      @for (f of sorted(); track f.key) {
        <li class="factor" [class]="'factor ' + f.impact.toLowerCase()">
          <div class="head">
            <span class="icon sm filled impact-icon">{{ icon(f) }}</span>
            <span class="name">{{ f.name }}</span>
            <span class="value">{{ f.displayValue }}</span>
            <span class="pts tnum">{{ f.contribution > 0 ? '+' : '' }}{{ f.contribution | number: '1.0-0' }}</span>
          </div>
          <div class="bar" aria-hidden="true">
            <span class="mid"></span>
            <span
              class="fill"
              [style.width.%]="width(f)"
              [style.left.%]="f.contribution >= 0 ? 50 : 50 - width(f)"
            ></span>
          </div>
          @if (!compact()) {
            <p class="reason">{{ f.reason }}</p>
          }
        </li>
      }
    </ul>
  `,
  styles: `
    .factors { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 14px; }
    .head { display: flex; align-items: center; gap: 8px; font-size: var(--lf-text-sm); }
    .name { font-weight: 600; flex: 1; min-width: 0; }
    .value { color: var(--lf-text-3); font-size: var(--lf-text-xs); white-space: nowrap; }
    .pts { font-weight: 700; min-width: 40px; text-align: right; }
    .impact-icon { font-size: 18px; }
    .positive .impact-icon, .positive .pts { color: var(--lf-emerald-600); }
    .negative .impact-icon, .negative .pts { color: var(--lf-red-600); }
    .neutral .impact-icon, .neutral .pts { color: var(--lf-text-3); }
    .bar { position: relative; height: 6px; background: var(--lf-surface-3); border-radius: 999px; margin: 8px 0 0 26px; }
    .mid { position: absolute; left: 50%; top: -3px; bottom: -3px; width: 2px; background: var(--lf-border-strong); border-radius: 2px; }
    .fill { position: absolute; top: 0; bottom: 0; border-radius: 999px; transition: width var(--lf-dur-slow) var(--lf-ease); }
    .positive .fill { background: var(--lf-emerald-500); }
    .negative .fill { background: var(--lf-red-500); }
    .neutral .fill { background: var(--lf-text-3); }
    .reason { margin: 6px 0 0 26px; font-size: var(--lf-text-sm); color: var(--lf-text-2); }
  `,
  imports: [DecimalPipe],
})
export class FactorListComponent {
  readonly factors = input.required<Factor[]>();
  readonly compact = input(false);

  protected readonly sorted = computed(() =>
    [...this.factors()].sort((a, b) => Math.abs(b.contribution) - Math.abs(a.contribution)),
  );
  private readonly maxAbs = computed(() => Math.max(1, ...this.factors().map((f) => Math.abs(f.contribution))));

  protected width(f: Factor): number {
    return Math.max(1.5, (Math.abs(f.contribution) / this.maxAbs()) * 50);
  }

  protected icon(f: Factor): string {
    return f.impact === 'POSITIVE' ? 'arrow_circle_up' : f.impact === 'NEGATIVE' ? 'arrow_circle_down' : 'remove_circle';
  }
}
