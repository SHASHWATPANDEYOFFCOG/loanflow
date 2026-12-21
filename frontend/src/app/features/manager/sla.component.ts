import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { OpsService } from '../../core/api';
import { AuthService } from '../../core/auth.service';
import { STATUS_META } from '../../core/format';
import { LoanStatus, LoanSummary, PageResponse, SlaOverview } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { SlaChipComponent, StatusBadgeComponent } from '../../shared/badges';
import { HoursPipe, InrPipe, LfDateTimePipe } from '../../shared/pipes';
import { EmptyStateComponent } from '../../shared/ui';

type Filter = 'breached' | 'due-soon' | 'open';

@Component({
  selector: 'lf-sla',
  imports: [InrPipe, HoursPipe, LfDateTimePipe, StatusBadgeComponent, SlaChipComponent, EmptyStateComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page">
      <header class="page-header">
        <div>
          <div class="eyebrow">Service levels</div>
          <h1>SLA monitor</h1>
          <p>Every stage has a time limit. A scheduler checks every 30 minutes, flags breaches, notifies officers and reassigns work stuck for twice the limit.</p>
        </div>
        <div class="actions">
          <button class="btn" (click)="load()"><span class="icon sm">refresh</span> Refresh</button>
          @if (auth.hasRole('MANAGER', 'ADMIN')) {
            <button class="btn primary" (click)="runCheck()" [disabled]="checking()">
              @if (checking()) { <span class="spinner"></span> } @else { <span class="icon sm">play_arrow</span> } Run check now
            </button>
          }
        </div>
      </header>

      @if (overview(); as o) {
        <div class="grid grid-3 stagger">
          <button class="card stat tile" [class.on]="filter() === 'breached'" (click)="setFilter('breached')">
            <span class="stat-label"><span class="icon-chip red"><span class="icon sm">alarm</span></span> Breached</span>
            <span class="stat-value danger-text">{{ o.breached }}</span>
            <span class="stat-foot">Past their SLA right now</span>
          </button>
          <button class="card stat tile" [class.on]="filter() === 'due-soon'" (click)="setFilter('due-soon')">
            <span class="stat-label"><span class="icon-chip amber"><span class="icon sm">hourglass_bottom</span></span> Due within 12h</span>
            <span class="stat-value warning-text">{{ o.dueSoon }}</span>
            <span class="stat-foot">Act on these next</span>
          </button>
          <button class="card stat tile" [class.on]="filter() === 'open'" (click)="setFilter('open')">
            <span class="stat-label"><span class="icon-chip green"><span class="icon sm">verified</span></span> On track</span>
            <span class="stat-value success-text">{{ o.onTrack }}</span>
            <span class="stat-foot">Comfortably within SLA</span>
          </button>
        </div>
      }

      <div class="grid grid-main-side mt-6">
        <section class="card">
          <div class="card-header">
            <div><h2>{{ titles[filter()] }}</h2><div class="card-sub">Soonest deadline first</div></div>
          </div>
          <div class="table-wrap mt-4">
            <table class="table">
              <thead><tr><th>Application</th><th>Status</th><th>SLA</th><th class="hide-sm">Officer</th><th class="right">Amount</th></tr></thead>
              <tbody>
                @for (a of apps()?.content ?? []; track a.id) {
                  <tr class="clickable" (click)="open(a)" (keydown.enter)="open(a)" tabindex="0">
                    <td><div class="cell-title">{{ a.applicantName }}</div><div class="cell-sub mono">{{ a.applicationNumber }}</div></td>
                    <td><lf-status-badge [status]="a.status" /></td>
                    <td><lf-sla-chip [due]="a.slaDueAt" [breached]="a.slaBreached" /><div class="cell-sub">{{ a.slaDueAt | lfDateTime }}</div></td>
                    <td class="hide-sm small">{{ a.assignedOfficerName ?? 'Unassigned' }}</td>
                    <td class="right tnum">{{ a.amount | inr }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          @if (apps(); as p) {
            @if (p.content.length === 0) {
              <lf-empty icon="celebration" title="Nothing here" message="No applications in this bucket." />
            } @else {
              <div class="pager">
                <span>{{ p.totalElements }} application{{ p.totalElements === 1 ? '' : 's' }}</span>
                <div class="pager-actions">
                  <button class="btn sm icon-only" [disabled]="p.page === 0" (click)="go(p.page - 1)" aria-label="Previous"><span class="icon sm">chevron_left</span></button>
                  <span class="small">{{ p.page + 1 }} / {{ p.totalPages || 1 }}</span>
                  <button class="btn sm icon-only" [disabled]="p.page + 1 >= p.totalPages" (click)="go(p.page + 1)" aria-label="Next"><span class="icon sm">chevron_right</span></button>
                </div>
              </div>
            }
          }
        </section>

        <aside class="stack">
          @if (overview(); as o) {
            <section class="card">
              <div class="card-header"><h3>Stage performance</h3></div>
              <div class="card-body stack-sm">
                @for (st of stages(); track st.status) {
                  <div>
                    <div class="row-between small"><span>{{ label(st.status) }}</span>
                      <span class="tnum" [class.danger-text]="st.over">{{ st.avgHours | hours }} <span class="subtle">/ {{ st.slaHours }}h</span></span></div>
                    <div class="progress thin mt-1" [class.red]="st.over" [class.green]="!st.over"><span [style.width.%]="st.pct"></span></div>
                  </div>
                }
              </div>
            </section>
            <section class="card">
              <div class="card-header"><h3>Officer load</h3></div>
              <div class="card-body stack-sm">
                @for (w of o.officerWorkload; track w.officerId) {
                  <div class="row-between small">
                    <span class="truncate">{{ w.name }}</span>
                    <span class="row" style="gap:6px"><span class="badge plain">{{ w.active }} active</span>
                      @if (w.breached) { <span class="badge red plain">{{ w.breached }} late</span> }</span>
                  </div>
                }
              </div>
            </section>
            <section class="card pad-sm small muted">
              <div class="strong" style="color:var(--lf-text)">Policies</div>
              @for (p of o.policies; track p.status) {
                <div class="row-between mt-1"><span>{{ label(p.status) }}</span><span class="tnum">{{ p.maxHours }}h</span></div>
              }
            </section>
          }
        </aside>
      </div>
    </div>
  `,
  styles: `
    .tile { text-align: left; cursor: pointer; border-width: 1px; transition: all var(--lf-dur-fast); font: inherit; color: inherit; }
    .tile:hover { border-color: var(--lf-border-strong); }
    .tile.on { border-color: var(--lf-primary); box-shadow: var(--lf-ring); }
  `,
})
export class SlaComponent {
  private readonly ops = inject(OpsService);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);
  protected readonly auth = inject(AuthService);

  protected readonly overview = signal<SlaOverview | null>(null);
  protected readonly apps = signal<PageResponse<LoanSummary> | null>(null);
  protected readonly filter = signal<Filter>('breached');
  protected readonly checking = signal(false);
  private page = 0;

  protected readonly titles: Record<Filter, string> = {
    breached: 'Breached applications',
    'due-soon': 'Due within 12 hours',
    open: 'All open applications',
  };

  protected readonly stages = computed(() =>
    (this.overview()?.avgTimePerStage ?? [])
      .filter((s) => s.slaHours)
      .map((s) => ({ ...s, over: s.avgHours > (s.slaHours ?? Infinity), pct: Math.min(100, (s.avgHours / (s.slaHours ?? 1)) * 100) })),
  );

  constructor() {
    this.load();
  }

  protected load(): void {
    this.ops.slaOverview().subscribe((o) => this.overview.set(o));
    this.loadApps();
  }

  private loadApps(): void {
    this.ops.slaApplications(this.filter(), this.page, 10).subscribe((p) => this.apps.set(p));
  }

  protected setFilter(f: Filter): void {
    this.filter.set(f);
    this.page = 0;
    this.loadApps();
  }

  protected go(p: number): void {
    this.page = p;
    this.loadApps();
  }

  protected runCheck(): void {
    this.checking.set(true);
    this.ops.runSlaCheck().subscribe({
      next: (r) => {
        this.checking.set(false);
        this.toast.success(`SLA check: ${r.newlyBreached} newly breached, ${r.escalated} escalated, ${r.reassigned} reassigned`);
        this.load();
      },
      error: () => this.checking.set(false),
    });
  }

  protected open(a: LoanSummary): void {
    void this.router.navigate(['/review', a.id]);
  }

  protected label(s: LoanStatus): string {
    return STATUS_META[s]?.label ?? s;
  }
}
