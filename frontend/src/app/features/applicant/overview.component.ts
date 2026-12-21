import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import { LoanService } from '../../core/api';
import { AuthService } from '../../core/auth.service';
import { BAND_META, STATUS_META } from '../../core/format';
import { ApplicantSummary, LoanSummary } from '../../core/models';
import { BandBadgeComponent, StatusBadgeComponent } from '../../shared/badges';
import { InrCompactPipe, InrPipe, LfDatePipe, RelTimePipe, TenurePipe } from '../../shared/pipes';
import { ScoreGaugeComponent } from '../../shared/score-gauge.component';
import { EmptyStateComponent, SkeletonComponent } from '../../shared/ui';

@Component({
  selector: 'lf-overview',
  imports: [
    RouterLink,
    InrPipe,
    InrCompactPipe,
    LfDatePipe,
    RelTimePipe,
    TenurePipe,
    StatusBadgeComponent,
    BandBadgeComponent,
    ScoreGaugeComponent,
    EmptyStateComponent,
    SkeletonComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './overview.component.html',
  styles: `
    .hero { padding: 32px; display: grid; grid-template-columns: minmax(0, 1fr) auto; gap: 24px; align-items: center; }
    .hero h1 { font-size: var(--lf-text-3xl); letter-spacing: -0.03em; }
    .hero p { margin-top: 8px; max-width: 520px; font-size: var(--lf-text-md); }
    .hero .actions { display: flex; gap: 10px; margin-top: 22px; flex-wrap: wrap; }
    .gauge-box { background: rgba(255,255,255,.96); border-radius: 18px; padding: 16px 18px 12px; text-align: center; color: var(--lf-text); box-shadow: 0 20px 40px -18px rgba(0,0,0,.45); }
    .gauge-box .cap { font-size: var(--lf-text-xs); color: var(--lf-text-3); margin-top: 6px; }
    .no-score { width: 240px; padding: 22px; border-radius: 18px; border: 1px dashed rgba(255,255,255,.35); text-align: center; }
    .no-score .icon { font-size: 36px; color: #7EA2FF; }
    .next { display: flex; gap: 14px; align-items: center; }
    .app-row { display: grid; grid-template-columns: minmax(0, 1.4fr) auto auto auto; gap: 16px; align-items: center; padding: 14px 20px; border-top: 1px solid var(--lf-border); color: inherit; text-decoration: none !important; transition: background var(--lf-dur-fast); }
    .app-row:hover { background: var(--lf-surface-2); }
    .app-row .num { font-weight: 600; }
    .quick { display: flex; gap: 14px; align-items: flex-start; padding: 18px; color: inherit; text-decoration: none !important; }
    .quick h3 { font-size: var(--lf-text-base); }
    .quick p { font-size: var(--lf-text-sm); color: var(--lf-text-2); margin-top: 2px; }
    .quick .go { margin-left: auto; color: var(--lf-text-3); transition: transform var(--lf-dur); }
    .quick:hover .go { transform: translateX(3px); color: var(--lf-primary); }
    @media (max-width: 900px) { .hero { grid-template-columns: 1fr; padding: 24px; } .hero h1 { font-size: var(--lf-text-2xl); } .app-row { grid-template-columns: 1fr auto; } .app-row .hide-md { display: none; } }
  `,
})
export class OverviewComponent {
  protected readonly auth = inject(AuthService);
  private readonly loans = inject(LoanService);

  protected readonly loading = signal(true);
  protected readonly summary = signal<ApplicantSummary | null>(null);
  protected readonly recent = signal<LoanSummary[]>([]);

  protected readonly greeting = computed(() => {
    const h = new Date().getHours();
    return h < 12 ? 'Good morning' : h < 17 ? 'Good afternoon' : 'Good evening';
  });
  protected readonly drafts = computed(() =>
    this.recent().filter((a) => a.status === 'DRAFT' || a.status === 'MORE_INFO_REQUIRED'),
  );
  protected readonly bandMeta = computed(() => {
    const b = this.summary()?.latestBand;
    return b ? BAND_META[b] : null;
  });

  constructor() {
    forkJoin({ summary: this.loans.summary(), recent: this.loans.mine({ size: 5, sort: 'createdAt,desc' }) }).subscribe({
      next: ({ summary, recent }) => {
        this.summary.set(summary);
        this.recent.set(recent.content);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  protected hint(a: LoanSummary): string {
    return STATUS_META[a.status].applicantHint;
  }

  protected link(a: LoanSummary): unknown[] {
    return a.status === 'DRAFT' ? ['/apply', a.id] : ['/applications', a.id];
  }
}
