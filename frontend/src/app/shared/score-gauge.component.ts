import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { BAND_META } from '../core/format';
import { ScoreBand } from '../core/models';

const MIN = 300;
const MAX = 900;
const R = 80;
const ARC = Math.PI * R; // half circle length

/** Semicircular FairScore gauge (300–900) with band segments and an animated sweep. */
@Component({
  selector: 'lf-score-gauge',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="gauge" [style.--gauge-size.px]="size()">
      <svg viewBox="0 0 200 116" role="img" [attr.aria-label]="'FairScore ' + score() + ', ' + label()">
        <defs>
          <linearGradient [attr.id]="gradId" x1="0" y1="0" x2="1" y2="0">
            <stop offset="0%" stop-color="#EF4444" />
            <stop offset="45%" stop-color="#F59E0B" />
            <stop offset="70%" stop-color="#2F66F3" />
            <stop offset="100%" stop-color="#10B981" />
          </linearGradient>
        </defs>
        <path class="track" d="M20 100 A80 80 0 0 1 180 100" />
        <path
          class="value"
          d="M20 100 A80 80 0 0 1 180 100"
          [attr.stroke]="'url(#' + gradId + ')'"
          [attr.stroke-dasharray]="arc"
          [attr.stroke-dashoffset]="offset()"
        />
        @for (t of ticks; track t.v) {
          <line [attr.x1]="t.x1" [attr.y1]="t.y1" [attr.x2]="t.x2" [attr.y2]="t.y2" class="tick" />
        }
        <circle [attr.cx]="needle().x" [attr.cy]="needle().y" r="7" class="knob" [attr.stroke]="color()" />
      </svg>
      <div class="readout">
        <div class="score tnum">{{ score() }}</div>
        <div class="band" [style.color]="color()">{{ label() }}</div>
        @if (showRange()) {
          <div class="range">out of 900</div>
        }
      </div>
    </div>
  `,
  styles: `
    :host { display: inline-block; }
    .gauge { position: relative; width: var(--gauge-size); max-width: 100%; }
    svg { width: 100%; display: block; overflow: visible; }
    .track { fill: none; stroke: var(--lf-surface-3); stroke-width: 14; stroke-linecap: round; }
    .value {
      fill: none; stroke-width: 14; stroke-linecap: round;
      transition: stroke-dashoffset 1100ms var(--lf-ease);
      animation: sweep 1100ms var(--lf-ease) both;
    }
    .tick { stroke: #fff; stroke-width: 2; }
    .knob { fill: #fff; stroke-width: 4; filter: drop-shadow(0 2px 4px rgba(15,27,45,.25)); transition: cx 1100ms var(--lf-ease), cy 1100ms var(--lf-ease); }
    .readout { position: absolute; left: 0; right: 0; bottom: 2px; text-align: center; }
    .score { font-size: calc(var(--gauge-size) * 0.165); font-weight: 800; letter-spacing: -0.04em; line-height: 1; color: var(--lf-text); }
    .band { font-weight: 700; font-size: calc(var(--gauge-size) * 0.068); margin-top: 4px; letter-spacing: 0.01em; }
    .range { font-size: 11px; color: var(--lf-text-3); margin-top: 2px; }
    @keyframes sweep { from { stroke-dashoffset: 251.33; } }
  `,
})
export class ScoreGaugeComponent {
  readonly score = input.required<number>();
  readonly band = input<ScoreBand | null>(null);
  readonly size = input(240);
  readonly showRange = input(true);

  protected readonly gradId = `g${Math.random().toString(36).slice(2, 8)}`;
  protected readonly arc = ARC;

  private readonly fraction = computed(() => Math.min(1, Math.max(0, (this.score() - MIN) / (MAX - MIN))));
  protected readonly offset = computed(() => ARC * (1 - this.fraction()));
  protected readonly needle = computed(() => {
    const angle = Math.PI * (1 - this.fraction());
    return { x: 100 + R * Math.cos(angle), y: 100 - R * Math.sin(angle) };
  });
  protected readonly label = computed(() => (this.band() ? BAND_META[this.band()!].label : ''));
  protected readonly color = computed(() => (this.band() ? BAND_META[this.band()!].color : 'var(--lf-text-2)'));

  /** Band boundaries at 600, 700 and 800. */
  protected readonly ticks = [600, 700, 800].map((v) => {
    const angle = Math.PI * (1 - (v - MIN) / (MAX - MIN));
    const c = Math.cos(angle);
    const s = Math.sin(angle);
    return { v, x1: 100 + 72 * c, y1: 100 - 72 * s, x2: 100 + 88 * c, y2: 100 - 88 * s };
  });
}
