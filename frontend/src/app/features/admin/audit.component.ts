import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AdminApi } from '../../core/api';
import { ROLE_LABEL } from '../../core/format';
import { PageResponse, Role, ScoreAudit, StatusHistory } from '../../core/models';
import { BandBadgeComponent, StatusBadgeComponent } from '../../shared/badges';
import { HumanizePipe, LfDateTimePipe } from '../../shared/pipes';

type Tab = 'scores' | 'transitions';

@Component({
  selector: 'lf-audit',
  imports: [RouterLink, LfDateTimePipe, HumanizePipe, BandBadgeComponent, StatusBadgeComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page">
      <header class="page-header">
        <div>
          <div class="eyebrow">Compliance</div>
          <h1>Audit log</h1>
          <p>Every FairScore computation (model version and input hash, so any score can be reproduced) and every status change with who made it and why.</p>
        </div>
      </header>

      <section class="card">
        <div class="tabs" style="padding: 0 12px">
          <button [class.active]="tab() === 'scores'" (click)="setTab('scores')"><span class="icon sm">speed</span> FairScore computations</button>
          <button [class.active]="tab() === 'transitions'" (click)="setTab('transitions')"><span class="icon sm">swap_horiz</span> Status transitions</button>
        </div>

        <div class="table-wrap">
          @if (tab() === 'scores') {
            <table class="table">
              <thead><tr><th>When</th><th>Application</th><th>Score</th><th>Model</th><th class="hide-sm">Input hash</th><th>Trigger</th><th class="hide-sm">By</th></tr></thead>
              <tbody>
                @for (s of scores()?.content ?? []; track s.id) {
                  <tr>
                    <td class="small nowrap">{{ s.computedAt | lfDateTime }}</td>
                    <td><a class="mono small" [routerLink]="['/review', s.applicationId]">{{ s.applicationNumber }}</a></td>
                    <td><lf-band-badge [band]="s.band" [score]="s.score" /></td>
                    <td class="mono xs">{{ s.modelVersion }}</td>
                    <td class="hide-sm mono xs subtle" [attr.title]="s.inputHash">{{ s.inputHash.slice(0, 12) }}…</td>
                    <td><span class="badge plain">{{ s.triggerSource | humanize }}</span></td>
                    <td class="hide-sm small">{{ s.computedBy ?? 'System' }}</td>
                  </tr>
                }
              </tbody>
            </table>
          } @else {
            <table class="table">
              <thead><tr><th>When</th><th>Application</th><th>Change</th><th>By</th><th class="hide-sm">Comment</th></tr></thead>
              <tbody>
                @for (h of transitions()?.content ?? []; track h.id) {
                  <tr>
                    <td class="small nowrap">{{ h.changedAt | lfDateTime }}</td>
                    <td><a class="mono small" [routerLink]="['/review', h.applicationId]">{{ h.applicationNumber }}</a></td>
                    <td class="nowrap">
                      @if (h.fromStatus) { <lf-status-badge [status]="h.fromStatus" /> <span class="icon sm subtle" style="vertical-align:-5px">arrow_forward</span> }
                      <lf-status-badge [status]="h.toStatus" />
                    </td>
                    <td class="small">{{ h.changedByName ?? 'System' }}<div class="cell-sub">{{ role(h.changedByRole) }}</div></td>
                    <td class="hide-sm small muted" style="max-width:320px">{{ h.comment || '—' }}</td>
                  </tr>
                }
              </tbody>
            </table>
          }
        </div>

        @let p = tab() === 'scores' ? scores() : transitions();
        @if (p) {
          <div class="pager">
            <span>{{ p.totalElements }} entries</span>
            <div class="pager-actions">
              <button class="btn sm icon-only" [disabled]="p.page === 0" (click)="go(p.page - 1)" aria-label="Previous"><span class="icon sm">chevron_left</span></button>
              <span class="small">{{ p.page + 1 }} / {{ p.totalPages || 1 }}</span>
              <button class="btn sm icon-only" [disabled]="p.page + 1 >= p.totalPages" (click)="go(p.page + 1)" aria-label="Next"><span class="icon sm">chevron_right</span></button>
            </div>
          </div>
        }
      </section>
    </div>
  `,
})
export class AuditComponent {
  private readonly api = inject(AdminApi);
  protected readonly tab = signal<Tab>('scores');
  protected readonly scores = signal<PageResponse<ScoreAudit> | null>(null);
  protected readonly transitions = signal<PageResponse<StatusHistory> | null>(null);

  constructor() {
    this.go(0);
  }

  protected setTab(t: Tab): void {
    this.tab.set(t);
    this.go(0);
  }

  protected go(page: number): void {
    if (this.tab() === 'scores') this.api.scoreAudit(page).subscribe((p) => this.scores.set(p));
    else this.api.transitionAudit(page).subscribe((p) => this.transitions.set(p));
  }

  protected role(r: Role | null): string {
    return r ? ROLE_LABEL[r] : '';
  }
}
