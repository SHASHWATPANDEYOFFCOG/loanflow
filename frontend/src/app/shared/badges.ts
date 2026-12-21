import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { BAND_META, STATUS_META } from '../core/format';
import { LoanStatus, ScoreBand } from '../core/models';

@Component({
  selector: 'lf-status-badge',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<span class="badge" [class]="'badge ' + meta().tone" [attr.title]="meta().applicantHint">{{ meta().label }}</span>`,
})
export class StatusBadgeComponent {
  readonly status = input.required<LoanStatus>();
  protected readonly meta = computed(() => STATUS_META[this.status()]);
}

@Component({
  selector: 'lf-band-badge',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (band(); as b) {
      <span class="badge plain" [class]="'badge plain ' + meta(b).tone">
        @if (score() !== null && score() !== undefined) {
          <strong class="tnum">{{ score() }}</strong>
        }
        {{ meta(b).label }}
      </span>
    } @else {
      <span class="subtle small">Not scored</span>
    }
  `,
})
export class BandBadgeComponent {
  readonly band = input<ScoreBand | null | undefined>(null);
  readonly score = input<number | null | undefined>(null);
  protected meta(b: ScoreBand) {
    return BAND_META[b];
  }
}

/** SLA countdown chip: green when on track, amber when due within 12 hours, red when breached. */
@Component({
  selector: 'lf-sla-chip',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (state(); as s) {
      <span class="badge" [class]="'badge ' + s.tone" [attr.title]="'SLA due ' + (due() ?? '')">
        {{ s.label }}
      </span>
    } @else {
      <span class="subtle small">—</span>
    }
  `,
})
export class SlaChipComponent {
  readonly due = input<string | null | undefined>(null);
  readonly breached = input<boolean | null | undefined>(false);

  protected readonly state = computed(() => {
    const due = this.due();
    if (!due) return null;
    const hours = (new Date(due).getTime() - Date.now()) / 3_600_000;
    if (this.breached() || hours < 0) {
      return { tone: 'red', label: `Breached ${fmt(-hours)} ago` };
    }
    if (hours <= 12) {
      return { tone: 'amber', label: `Due in ${fmt(hours)}` };
    }
    return { tone: 'green', label: `${fmt(hours)} left` };
  });
}

function fmt(hours: number): string {
  const h = Math.max(0, hours);
  if (h < 1) return `${Math.max(1, Math.round(h * 60))}m`;
  if (h < 48) return `${Math.round(h)}h`;
  return `${Math.round(h / 24)}d`;
}
