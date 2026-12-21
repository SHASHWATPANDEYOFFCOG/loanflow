import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { Subject, debounceTime, switchMap, startWith, tap, catchError, of } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { LoanService } from '../../core/api';
import { LoanStatus, LoanSummary, PageResponse } from '../../core/models';
import { BandBadgeComponent, StatusBadgeComponent } from '../../shared/badges';
import { InrPipe, LfDatePipe, RelTimePipe, TenurePipe } from '../../shared/pipes';
import { EmptyStateComponent } from '../../shared/ui';

const FILTERS: { key: string; label: string; statuses: LoanStatus[] }[] = [
  { key: 'all', label: 'All', statuses: [] },
  { key: 'action', label: 'Needs action', statuses: ['DRAFT', 'MORE_INFO_REQUIRED'] },
  { key: 'progress', label: 'In progress', statuses: ['SUBMITTED', 'UNDER_REVIEW', 'OFFICER_APPROVED', 'MANAGER_APPROVED'] },
  { key: 'done', label: 'Disbursed', statuses: ['DISBURSED'] },
  { key: 'rejected', label: 'Rejected', statuses: ['REJECTED'] },
];

@Component({
  selector: 'lf-my-applications',
  imports: [RouterLink, InrPipe, LfDatePipe, RelTimePipe, TenurePipe, StatusBadgeComponent, BandBadgeComponent, EmptyStateComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page">
      <header class="page-header">
        <div>
          <div class="eyebrow">Applications</div>
          <h1>My applications</h1>
          <p>Track every application from draft to disbursal. Open one to see its timeline, FairScore and next steps.</p>
        </div>
        <div class="actions"><a class="btn primary" routerLink="/apply"><span class="icon sm">add</span> New application</a></div>
      </header>

      <section class="card">
        <div class="toolbar">
          <div class="segmented" role="tablist">
            @for (f of filters; track f.key) {
              <button role="tab" [class.active]="filter() === f.key" [attr.aria-selected]="filter() === f.key" (click)="setFilter(f.key)">{{ f.label }}</button>
            }
          </div>
          <span class="grow"></span>
          <div class="search">
            <span class="icon sm">search</span>
            <input class="input" placeholder="Search by application number" (input)="search$.next($any($event.target).value)" aria-label="Search applications" />
          </div>
        </div>

        <div class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>Application</th>
                <th class="right">Amount</th>
                <th class="hide-sm">Tenure</th>
                <th class="hide-sm">EMI</th>
                <th>FairScore</th>
                <th>Status</th>
                <th class="hide-sm">Expected decision</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              @if (loading() && !page()) {
                @for (i of [1, 2, 3, 4]; track i) {
                  <tr><td colspan="8"><div class="skeleton line"></div></td></tr>
                }
              }
              @for (a of page()?.content ?? []; track a.id) {
                <tr class="clickable" (click)="open(a)" (keydown.enter)="open(a)" tabindex="0">
                  <td>
                    <div class="cell-title">{{ a.productName }}</div>
                    <div class="cell-sub mono">{{ a.applicationNumber }} · {{ a.createdAt | relTime }}</div>
                  </td>
                  <td class="right tnum strong">{{ a.amount | inr }}</td>
                  <td class="hide-sm">{{ a.tenureMonths | tenure }}</td>
                  <td class="hide-sm tnum">{{ a.emi | inr }}</td>
                  <td><lf-band-badge [band]="a.fairScoreBand" [score]="a.fairScore" /></td>
                  <td><lf-status-badge [status]="a.status" /></td>
                  <td class="hide-sm small muted">{{ a.expectedDecisionAt ? (a.expectedDecisionAt | lfDate) : '—' }}</td>
                  <td class="right">
                    @if (a.status === 'DRAFT' || a.status === 'MORE_INFO_REQUIRED') {
                      <span class="btn soft sm">Continue</span>
                    } @else {
                      <span class="icon sm subtle">chevron_right</span>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>

        @if (page(); as p) {
          @if (p.totalElements === 0) {
            <lf-empty icon="folder_open" title="Nothing here yet" [message]="filter() === 'all' ? 'Start an application and it will appear here.' : 'No applications match this filter.'">
              @if (filter() === 'all') { <a class="btn primary" routerLink="/apply">Start an application</a> }
            </lf-empty>
          } @else {
            <div class="pager">
              <span>{{ p.page * p.size + 1 }}–{{ p.page * p.size + p.content.length }} of {{ p.totalElements }}</span>
              <div class="pager-actions">
                <button class="btn sm icon-only" [disabled]="p.page === 0" (click)="go(p.page - 1)" aria-label="Previous page"><span class="icon sm">chevron_left</span></button>
                <span class="small">Page {{ p.page + 1 }} of {{ p.totalPages }}</span>
                <button class="btn sm icon-only" [disabled]="p.page + 1 >= p.totalPages" (click)="go(p.page + 1)" aria-label="Next page"><span class="icon sm">chevron_right</span></button>
              </div>
            </div>
          }
        }
      </section>
    </div>
  `,
})
export class MyApplicationsComponent {
  private readonly loans = inject(LoanService);
  private readonly router = inject(Router);

  protected readonly filters = FILTERS;
  protected readonly filter = signal('all');
  protected readonly loading = signal(true);
  protected readonly page = signal<PageResponse<LoanSummary> | null>(null);
  protected readonly search$ = new Subject<string>();
  private readonly reload$ = new Subject<void>();
  private query = '';
  private pageIndex = 0;

  constructor() {
    this.search$.pipe(debounceTime(300), takeUntilDestroyed()).subscribe((q) => {
      this.query = q.trim();
      this.pageIndex = 0;
      this.reload$.next();
    });
    this.reload$
      .pipe(
        startWith(undefined),
        tap(() => this.loading.set(true)),
        switchMap(() =>
          this.loans
            .mine({
              status: FILTERS.find((f) => f.key === this.filter())!.statuses,
              q: this.query || undefined,
              page: this.pageIndex,
              size: 10,
              sort: 'createdAt,desc',
            })
            .pipe(catchError(() => of(null))),
        ),
        takeUntilDestroyed(),
      )
      .subscribe((page) => {
        this.loading.set(false);
        if (page) this.page.set(page);
      });
  }

  protected setFilter(key: string): void {
    this.filter.set(key);
    this.pageIndex = 0;
    this.reload$.next();
  }

  protected go(page: number): void {
    this.pageIndex = page;
    this.reload$.next();
  }

  protected open(a: LoanSummary): void {
    void this.router.navigate(a.status === 'DRAFT' ? ['/apply', a.id] : ['/applications', a.id]);
  }
}
