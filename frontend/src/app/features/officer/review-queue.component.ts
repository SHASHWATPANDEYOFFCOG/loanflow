import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router } from '@angular/router';
import { Subject, catchError, debounceTime, of, startWith, switchMap, tap } from 'rxjs';
import { LoanService, ReviewService } from '../../core/api';
import { AuthService } from '../../core/auth.service';
import { STATUS_META } from '../../core/format';
import { LoanProduct, LoanStatus, LoanSummary, PageResponse, ReviewQueueQuery } from '../../core/models';
import { BandBadgeComponent, SlaChipComponent, StatusBadgeComponent } from '../../shared/badges';
import { InrPipe, RelTimePipe, TenurePipe } from '../../shared/pipes';
import { EmptyStateComponent } from '../../shared/ui';

type Preset = 'mine' | 'new' | 'all' | 'breached' | 'manager';

const QUEUE_STATUSES: LoanStatus[] = ['SUBMITTED', 'UNDER_REVIEW', 'MORE_INFO_REQUIRED', 'OFFICER_APPROVED', 'MANAGER_APPROVED'];

@Component({
  selector: 'lf-review-queue',
  imports: [InrPipe, RelTimePipe, TenurePipe, StatusBadgeComponent, BandBadgeComponent, SlaChipComponent, EmptyStateComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './review-queue.component.html',
  styles: `
    .presets { display: flex; gap: 10px; flex-wrap: wrap; margin-bottom: 16px; }
    .preset { display: flex; align-items: center; gap: 10px; padding: 12px 16px; border-radius: 14px; border: 1px solid var(--lf-border); background: var(--lf-surface); cursor: pointer; font-weight: 600; font-size: var(--lf-text-sm); transition: all var(--lf-dur-fast); box-shadow: var(--lf-shadow-xs); }
    .preset:hover { border-color: var(--lf-border-strong); }
    .preset.active { border-color: var(--lf-primary); background: var(--lf-blue-50); color: var(--lf-primary); box-shadow: var(--lf-ring); }
    .filters { display: flex; gap: 10px; flex-wrap: wrap; align-items: center; }
    .status-chips { display: flex; gap: 6px; flex-wrap: wrap; padding: 10px 16px; border-bottom: 1px solid var(--lf-border); background: var(--lf-surface-2); }
    .s-chip { height: 30px; padding: 0 12px; border-radius: 999px; border: 1px solid var(--lf-border-strong); background: var(--lf-surface); font-size: 12px; font-weight: 600; cursor: pointer; color: var(--lf-text-2); }
    .s-chip.on { background: var(--lf-navy-900); border-color: var(--lf-navy-900); color: #fff; }
    .amount-range { display: flex; align-items: center; gap: 6px; }
    .amount-range .input { width: 120px; }
    tr.breached td:first-child { box-shadow: inset 3px 0 0 var(--lf-red-500); }
    .applicant { display: flex; align-items: center; gap: 10px; }
    .ava { width: 32px; height: 32px; border-radius: 50%; background: var(--lf-surface-3); color: var(--lf-text-2); display: grid; place-items: center; font-size: 12px; font-weight: 700; flex-shrink: 0; }
  `,
})
export class ReviewQueueComponent {
  private readonly review = inject(ReviewService);
  private readonly loans = inject(LoanService);
  private readonly router = inject(Router);
  protected readonly auth = inject(AuthService);

  protected readonly queueStatuses = QUEUE_STATUSES;
  protected readonly products = signal<LoanProduct[]>([]);
  protected readonly page = signal<PageResponse<LoanSummary> | null>(null);
  protected readonly loading = signal(true);

  protected readonly preset = signal<Preset>(this.auth.hasRole('LOAN_OFFICER') ? 'new' : this.auth.hasRole('MANAGER') ? 'manager' : 'all');
  protected readonly statuses = signal<LoanStatus[]>([]);
  protected readonly productId = signal<number | null>(null);
  protected readonly minAmount = signal<number | null>(null);
  protected readonly maxAmount = signal<number | null>(null);
  protected readonly q = signal('');
  protected readonly sort = signal<{ field: string; dir: 'asc' | 'desc' }>({ field: 'createdAt', dir: 'desc' });
  protected readonly pageIndex = signal(0);
  protected readonly size = signal(20);

  protected readonly presets = computed(() => {
    const list: { key: Preset; label: string; icon: string }[] = [];
    if (this.auth.hasRole('LOAN_OFFICER', 'ADMIN')) {
      list.push({ key: 'new', label: 'New & unassigned', icon: 'fiber_new' }, { key: 'mine', label: 'Assigned to me', icon: 'person' });
    }
    if (this.auth.hasRole('MANAGER', 'ADMIN')) {
      list.push({ key: 'manager', label: 'Awaiting manager', icon: 'shield_person' });
    }
    list.push({ key: 'breached', label: 'SLA breached', icon: 'alarm' }, { key: 'all', label: 'All open', icon: 'inbox' });
    return list;
  });

  private readonly search$ = new Subject<string>();
  private readonly reload$ = new Subject<void>();

  constructor() {
    this.loans.products().subscribe((p) => this.products.set(p));
    this.search$.pipe(debounceTime(300), takeUntilDestroyed()).subscribe((v) => {
      this.q.set(v.trim());
      this.pageIndex.set(0);
      this.reload$.next();
    });
    this.reload$
      .pipe(
        startWith(undefined),
        tap(() => this.loading.set(true)),
        switchMap(() => this.review.queue(this.buildQuery()).pipe(catchError(() => of(null)))),
        takeUntilDestroyed(),
      )
      .subscribe((p) => {
        this.loading.set(false);
        if (p) this.page.set(p);
      });
  }

  private buildQuery(): ReviewQueueQuery {
    const preset = this.preset();
    const chosen = this.statuses();
    let status: LoanStatus[] = chosen.length ? chosen : QUEUE_STATUSES;
    if (!chosen.length) {
      if (preset === 'new') status = ['SUBMITTED'];
      if (preset === 'mine') status = ['UNDER_REVIEW', 'MORE_INFO_REQUIRED', 'OFFICER_APPROVED'];
      if (preset === 'manager') status = ['OFFICER_APPROVED', 'MANAGER_APPROVED'];
    }
    return {
      status,
      productId: this.productId(),
      minAmount: this.minAmount(),
      maxAmount: this.maxAmount(),
      q: this.q() || null,
      assignedToMe: preset === 'mine',
      unassigned: preset === 'new',
      slaBreached: preset === 'breached' ? true : null,
      page: this.pageIndex(),
      size: this.size(),
      sort: `${this.sort().field},${this.sort().dir}`,
    };
  }

  protected reload(resetPage = true): void {
    if (resetPage) this.pageIndex.set(0);
    this.reload$.next();
  }

  protected setPreset(p: Preset): void {
    this.preset.set(p);
    this.statuses.set([]);
    if (p === 'breached') this.sort.set({ field: 'slaDueAt', dir: 'asc' });
    this.reload();
  }

  protected toggleStatus(s: LoanStatus): void {
    this.statuses.update((list) => (list.includes(s) ? list.filter((x) => x !== s) : [...list, s]));
    this.reload();
  }

  protected sortBy(field: string): void {
    const cur = this.sort();
    this.sort.set({ field, dir: cur.field === field && cur.dir === 'desc' ? 'asc' : 'desc' });
    this.reload(false);
  }

  protected sortIcon(field: string): string {
    const s = this.sort();
    return s.field !== field ? 'unfold_more' : s.dir === 'asc' ? 'arrow_upward' : 'arrow_downward';
  }

  protected onSearch(v: string): void {
    this.search$.next(v);
  }

  protected setNumber(sig: 'min' | 'max' | 'product', raw: string): void {
    const v = raw === '' ? null : Number(raw);
    if (sig === 'min') this.minAmount.set(v);
    else if (sig === 'max') this.maxAmount.set(v);
    else this.productId.set(v);
    this.reload();
  }

  protected go(p: number): void {
    this.pageIndex.set(p);
    this.reload(false);
  }

  protected setSize(s: number): void {
    this.size.set(s);
    this.reload();
  }

  protected clearFilters(): void {
    this.statuses.set([]);
    this.productId.set(null);
    this.minAmount.set(null);
    this.maxAmount.set(null);
    this.reload();
  }

  protected open(a: LoanSummary): void {
    void this.router.navigate(['/review', a.id]);
  }

  protected label(s: LoanStatus): string {
    return STATUS_META[s].label;
  }

  protected initials(name: string): string {
    return name.split(' ').filter(Boolean).slice(0, 2).map((p) => p[0]).join('').toUpperCase();
  }

  protected readonly hasFilters = computed(
    () => this.statuses().length > 0 || this.productId() !== null || this.minAmount() !== null || this.maxAmount() !== null,
  );
}
