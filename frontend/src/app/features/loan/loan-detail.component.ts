import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import { LoanService, ReviewService } from '../../core/api';
import { AuthService } from '../../core/auth.service';
import { CATEGORY_LABEL, EMPLOYMENT_LABEL, STATUS_META, fileSize } from '../../core/format';
import { apiCode, apiMessage } from '../../core/interceptors';
import { LoanDetail, LoanStatus, RejectionReason, StatusHistory, WorkflowAction } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { BandBadgeComponent, SlaChipComponent, StatusBadgeComponent } from '../../shared/badges';
import { InrPipe, LfDatePipe, LfDateTimePipe, PctPipe, RelTimePipe, TenurePipe } from '../../shared/pipes';
import { TimelineComponent } from '../../shared/timeline.component';
import { EmptyStateComponent } from '../../shared/ui';
import { FairScorePanelComponent } from './fairscore-panel.component';
import { PathToYesComponent } from './path-to-yes.component';

interface ActionMeta {
  label: string;
  icon: string;
  style: string;
  needsComment: boolean;
  confirm: string;
}

const ACTION_META: Record<WorkflowAction, ActionMeta> = {
  SUBMIT: { label: 'Submit application', icon: 'send', style: 'primary', needsComment: false, confirm: 'Submit' },
  PICK_UP: { label: 'Pick up for review', icon: 'front_hand', style: 'primary', needsComment: false, confirm: 'Pick up' },
  APPROVE: { label: 'Approve', icon: 'check_circle', style: 'success', needsComment: true, confirm: 'Confirm approval' },
  REJECT: { label: 'Reject', icon: 'cancel', style: 'danger', needsComment: true, confirm: 'Confirm rejection' },
  REQUEST_INFO: { label: 'Request more info', icon: 'help', style: '', needsComment: true, confirm: 'Send request' },
  DISBURSE: { label: 'Mark disbursed', icon: 'payments', style: 'success', needsComment: true, confirm: 'Confirm disbursal' },
};

const PROGRESS: { status: LoanStatus[]; label: string }[] = [
  { status: ['SUBMITTED'], label: 'Submitted' },
  { status: ['UNDER_REVIEW', 'MORE_INFO_REQUIRED'], label: 'In review' },
  { status: ['OFFICER_APPROVED'], label: 'Officer approved' },
  { status: ['MANAGER_APPROVED'], label: 'Manager approved' },
  { status: ['DISBURSED'], label: 'Disbursed' },
];

type Tab = 'overview' | 'fairscore' | 'documents' | 'activity';

@Component({
  selector: 'lf-loan-detail',
  imports: [
    RouterLink,
    InrPipe,
    PctPipe,
    TenurePipe,
    LfDatePipe,
    LfDateTimePipe,
    RelTimePipe,
    StatusBadgeComponent,
    BandBadgeComponent,
    SlaChipComponent,
    TimelineComponent,
    FairScorePanelComponent,
    PathToYesComponent,
    EmptyStateComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './loan-detail.component.html',
  styleUrl: './loan-detail.component.scss',
})
export class LoanDetailComponent {
  readonly id = input.required<string>();

  private readonly loans = inject(LoanService);
  private readonly review = inject(ReviewService);
  protected readonly auth = inject(AuthService);
  private readonly toast = inject(ToastService);
  private readonly route = inject(ActivatedRoute);

  protected readonly detail = signal<LoanDetail | null>(null);
  protected readonly history = signal<StatusHistory[]>([]);
  protected readonly reasons = signal<RejectionReason[]>([]);
  protected readonly loading = signal(true);
  protected readonly notFound = signal(false);
  protected readonly tab = signal<Tab>('overview');
  protected readonly activeAction = signal<WorkflowAction | null>(null);
  protected readonly comment = signal('');
  protected readonly reasonCode = signal('');
  protected readonly acting = signal(false);
  protected readonly actionError = signal<string | null>(null);
  protected readonly justSubmitted = signal(this.route.snapshot.queryParamMap.get('submitted') === '1');

  protected readonly staff = computed(() => !this.auth.hasRole('APPLICANT'));
  protected readonly backLink = computed(() => (this.staff() ? '/review' : '/applications'));
  protected readonly actionMeta = ACTION_META;
  protected readonly fileSize = fileSize;

  protected readonly actions = computed(() => (this.detail()?.allowedActions ?? []) as WorkflowAction[]);
  protected readonly staffActions = computed(() => this.actions().filter((a) => a !== 'SUBMIT'));
  protected readonly selectedReason = computed(() => this.reasons().find((r) => r.code === this.reasonCode()) ?? null);

  protected readonly progress = computed(() => {
    const d = this.detail();
    if (!d) return [];
    const steps = PROGRESS.filter((p) => d.requiresManagerApproval || !p.status.includes('MANAGER_APPROVED'));
    const idx = steps.findIndex((p) => p.status.includes(d.status));
    const terminalIdx = d.status === 'REJECTED' ? this.rejectedAt(d, steps.length) : idx;
    return steps.map((p, i) => ({
      label: p.label,
      state:
        d.status === 'REJECTED'
          ? i < terminalIdx
            ? 'done'
            : i === terminalIdx
              ? 'rejected'
              : 'upcoming'
          : d.status === 'DRAFT'
            ? 'upcoming'
            : i < idx || d.status === 'DISBURSED'
              ? 'done'
              : i === idx
                ? 'current'
                : 'upcoming',
    }));
  });

  protected readonly categoryTotals = computed(() => {
    const totals = this.detail()?.statement?.categoryTotals ?? {};
    const entries = Object.entries(totals).filter(([, v]) => v > 0);
    const max = Math.max(1, ...entries.map(([, v]) => v));
    return entries
      .sort((a, b) => b[1] - a[1])
      .map(([k, v]) => ({ key: k, label: CATEGORY_LABEL[k] ?? k, value: v, pct: (v / max) * 100, income: ['SALARY', 'GIG_INCOME', 'UPI_INCOME'].includes(k), risky: ['BETTING', 'BOUNCE_PENALTY'].includes(k) }));
  });

  constructor() {
    effect(() => {
      const id = Number(this.id());
      if (id) this.load(id);
    });
    if (this.staff()) {
      this.review.rejectionReasons().subscribe((r) => this.reasons.set(r));
    }
  }

  private load(id: number): void {
    this.loading.set(true);
    forkJoin({ detail: this.loans.get(id), history: this.loans.history(id) }).subscribe({
      next: ({ detail, history }) => {
        this.detail.set(detail);
        this.history.set(history);
        this.loading.set(false);
        if (detail.status === 'REJECTED' && !this.staff()) this.tab.set('overview');
      },
      error: () => {
        this.loading.set(false);
        this.notFound.set(true);
      },
    });
  }

  private rejectedAt(d: LoanDetail, len: number): number {
    // Show the rejection on the stage it happened at, based on the last non-rejected status in history
    const last = [...this.history()].reverse().find((h) => h.toStatus === 'REJECTED');
    const from = last?.fromStatus;
    const map: Partial<Record<LoanStatus, number>> = { SUBMITTED: 1, UNDER_REVIEW: 1, MORE_INFO_REQUIRED: 1, OFFICER_APPROVED: 2 };
    return Math.min(len - 1, from ? (map[from] ?? 1) : 1);
  }

  protected statusHint(s: LoanStatus): string {
    return STATUS_META[s].applicantHint;
  }

  protected employment(d: LoanDetail): string {
    return d.employmentType ? EMPLOYMENT_LABEL[d.employmentType] : '—';
  }

  protected chooseAction(a: WorkflowAction): void {
    this.actionError.set(null);
    if (!ACTION_META[a].needsComment) {
      this.perform(a);
      return;
    }
    this.activeAction.set(this.activeAction() === a ? null : a);
    this.comment.set('');
    this.reasonCode.set('');
  }

  protected perform(a: WorkflowAction): void {
    const d = this.detail();
    if (!d) return;
    const meta = ACTION_META[a];
    if (meta.needsComment && !this.comment().trim()) {
      this.actionError.set('Add a comment. Every decision is recorded with a reason.');
      return;
    }
    if (a === 'REJECT' && !this.reasonCode()) {
      this.actionError.set('Choose a rejection reason so the applicant knows why.');
      return;
    }
    this.acting.set(true);
    this.actionError.set(null);
    const body = meta.needsComment ? { comment: this.comment().trim(), reasonCode: a === 'REJECT' ? this.reasonCode() : null } : undefined;
    this.loans.act(d.id, a, body).subscribe({
      next: (updated) => {
        this.acting.set(false);
        this.activeAction.set(null);
        this.detail.set(updated);
        this.loans.history(d.id).subscribe((h) => this.history.set(h));
        this.toast.success(`${updated.applicationNumber} → ${STATUS_META[updated.status].label}`);
      },
      error: (err: unknown) => {
        this.acting.set(false);
        const code = apiCode(err);
        this.actionError.set(
          code === 'INVALID_STATUS_TRANSITION'
            ? 'This application changed in the meantime. Refresh to see its latest status.'
            : apiMessage(err, 'Action failed'),
        );
      },
    });
  }

  protected download(docId: number, name: string): void {
    this.loans.downloadDocument(docId).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = name;
        a.click();
        setTimeout(() => URL.revokeObjectURL(url), 1000);
      },
      error: () => this.toast.error('Could not download that document'),
    });
  }
}
