import { Location, LowerCasePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, input, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable, toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { catchError, debounceTime, distinctUntilChanged, filter, map, of, switchMap } from 'rxjs';
import { LoanService } from '../../core/api';
import { AuthService } from '../../core/auth.service';
import { EMPLOYMENT_LABEL, calculateEmi, fileSize } from '../../core/format';
import { apiDetails, apiMessage } from '../../core/interceptors';
import {
  DocumentInfo,
  Eligibility,
  EmploymentType,
  FairScore,
  LoanApplicationRequest,
  LoanDetail,
  LoanProduct,
} from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { BandBadgeComponent } from '../../shared/badges';
import { EmiPreviewComponent } from '../../shared/emi-preview.component';
import { FactorListComponent } from '../../shared/factor-list.component';
import { InrPipe, PctPipe, TenurePipe } from '../../shared/pipes';
import { ScoreGaugeComponent } from '../../shared/score-gauge.component';

export const WIZARD_STEPS = [
  { key: 'loan', title: 'Loan details', icon: 'request_quote' },
  { key: 'you', title: 'About you', icon: 'badge' },
  { key: 'statement', title: 'Bank statement', icon: 'account_balance' },
  { key: 'documents', title: 'Documents', icon: 'upload_file' },
  { key: 'review', title: 'Review & submit', icon: 'fact_check' },
] as const;

const PRODUCT_ICON: Record<string, string> = {
  'Home Loan': 'home',
  'Personal Loan': 'person',
  'Car Loan': 'directions_car',
  'Education Loan': 'school',
};

type AaPhase = 'idle' | 'consent' | 'fetching' | 'done';

@Component({
  selector: 'lf-apply-wizard',
  imports: [
    ReactiveFormsModule,
    LowerCasePipe,
    RouterLink,
    InrPipe,
    PctPipe,
    TenurePipe,
    EmiPreviewComponent,
    ScoreGaugeComponent,
    FactorListComponent,
    BandBadgeComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './apply-wizard.component.html',
  styleUrl: './apply-wizard.component.scss',
})
export class ApplyWizardComponent implements OnInit {
  /** Route param when resuming a draft. */
  readonly id = input<string | undefined>(undefined);

  private readonly fb = inject(NonNullableFormBuilder);
  private readonly loans = inject(LoanService);
  private readonly auth = inject(AuthService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);
  private readonly location = inject(Location);

  protected readonly steps = WIZARD_STEPS;
  protected readonly employmentTypes = Object.entries(EMPLOYMENT_LABEL) as [EmploymentType, string][];
  protected readonly fileSize = fileSize;

  readonly step = signal(0);
  readonly appId = signal<number | null>(null);
  protected readonly detail = signal<LoanDetail | null>(null);
  protected readonly products = signal<LoanProduct[]>([]);
  protected readonly loadingDraft = signal(false);
  protected readonly saving = signal(false);
  protected readonly submitting = signal(false);
  protected readonly stepError = signal<string | null>(null);
  protected readonly fairScore = signal<FairScore | null>(null);
  protected readonly documents = signal<DocumentInfo[]>([]);
  protected readonly uploadingDoc = signal(false);
  protected readonly uploadingStatement = signal(false);
  protected readonly statementErrors = signal<string[]>([]);
  protected readonly dragOver = signal<'statement' | 'doc' | null>(null);
  protected readonly aaPhase = signal<AaPhase>('idle');
  protected readonly aaProgress = signal(0);
  protected readonly aaHandle = signal('');
  protected readonly consentGiven = signal(false);

  readonly form = this.fb.group({
    productId: [0, [Validators.required, Validators.min(1)]],
    amount: [500000, [Validators.required, Validators.min(1000)]],
    tenureMonths: [60, [Validators.required, Validators.min(1), Validators.max(480)]],
    purpose: ['', Validators.maxLength(500)],
    employmentType: ['' as EmploymentType | '', Validators.required],
    employerName: ['', Validators.maxLength(120)],
    monthlyIncome: [0, [Validators.required, Validators.min(0)]],
    coApplicantIncome: [0, Validators.min(0)],
  });

  private readonly value = toSignal(this.form.valueChanges.pipe(map(() => this.form.getRawValue())), {
    initialValue: this.form.getRawValue(),
  });

  readonly selectedProduct = computed(() => this.products().find((p) => p.id === this.value().productId) ?? null);
  protected readonly rate = computed(() => this.selectedProduct()?.interestRate ?? 10);
  protected readonly totalIncome = computed(
    () => (Number(this.value().monthlyIncome) || 0) + (Number(this.value().coApplicantIncome) || 0),
  );
  protected readonly emi = computed(() => calculateEmi(Number(this.value().amount), this.rate(), Number(this.value().tenureMonths)));
  protected readonly amountFill = computed(() => this.fill(Number(this.value().amount), this.selectedProduct()?.minAmount, this.selectedProduct()?.maxAmount));
  protected readonly tenureFill = computed(() =>
    this.fill(Number(this.value().tenureMonths), this.selectedProduct()?.minTenureMonths, this.selectedProduct()?.maxTenureMonths),
  );
  protected readonly editable = computed(() => {
    const d = this.detail();
    return !d || d.status === 'DRAFT' || d.status === 'MORE_INFO_REQUIRED';
  });

  /** Server-side eligibility (uses statement income once a FairScore exists). */
  protected readonly eligibility = toSignal(
    toObservable(computed(() => ({ v: this.value(), rate: this.rate() }))).pipe(
      debounceTime(450),
      filter(({ v }) => v.amount >= 1000 && v.tenureMonths >= 1),
      map(({ v, rate }) => ({ amount: Number(v.amount), tenure: Number(v.tenureMonths), rate, income: this.totalIncome() })),
      distinctUntilChanged((a, b) => JSON.stringify(a) === JSON.stringify(b)),
      switchMap((q) => this.loans.eligibility(q.amount, q.rate, q.tenure, q.income || null).pipe(catchError(() => of(null)))),
    ),
    { initialValue: null as Eligibility | null },
  );

  ngOnInit(): void {
    const user = this.auth.user();
    this.form.patchValue({ monthlyIncome: user?.monthlyIncome ?? 0 });
    this.aaHandle.set((user?.fullName.split(' ')[0] ?? '').toLowerCase());

    this.loans
      .products()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((products) => {
        this.products.set(products.filter((p) => p.active));
        const id = Number(this.id());
        if (id) {
          this.loadDraft(id);
        } else {
          this.applyQueryPrefill(products);
        }
      });
  }

  // ---------- Navigation ----------

  protected goTo(index: number): void {
    if (index < this.step()) {
      this.step.set(index);
      this.stepError.set(null);
      return;
    }
    // Moving forward: validate every step in between
    for (let i = this.step(); i < index; i++) {
      const error = this.validateStep(i);
      if (error) {
        this.step.set(i);
        this.stepError.set(error);
        return;
      }
    }
    this.next(index);
  }

  next(target = this.step() + 1): void {
    const error = this.validateStep(this.step());
    if (error) {
      this.stepError.set(error);
      this.markStepTouched(this.step());
      return;
    }
    this.stepError.set(null);
    // Persist the draft as soon as we know enough to create it (after "About you")
    if (this.step() <= 1 && target >= 2 && this.editable()) {
      this.saveDraft(() => this.step.set(target));
      return;
    }
    this.step.set(target);
  }

  protected back(): void {
    this.stepError.set(null);
    this.step.update((s) => Math.max(0, s - 1));
  }

  validateStep(index: number): string | null {
    const v = this.form.getRawValue();
    const p = this.selectedProduct();
    if (index === 0) {
      if (!p) return 'Choose a loan product to continue.';
      if (!(v.amount >= p.minAmount && v.amount <= p.maxAmount)) {
        return `${p.name} amount must be between ₹${p.minAmount.toLocaleString('en-IN')} and ₹${p.maxAmount.toLocaleString('en-IN')}.`;
      }
      if (!(v.tenureMonths >= p.minTenureMonths && v.tenureMonths <= p.maxTenureMonths)) {
        return `${p.name} tenure must be between ${p.minTenureMonths} and ${p.maxTenureMonths} months.`;
      }
      if (this.form.controls.purpose.invalid) return 'Purpose must be 500 characters or fewer.';
    }
    if (index === 1) {
      if (!v.employmentType) return 'Tell us how you earn.';
      if (!(Number(v.monthlyIncome) >= 0) || this.form.controls.monthlyIncome.invalid) return 'Enter your monthly income.';
      if (this.form.controls.coApplicantIncome.invalid) return 'Co-applicant income cannot be negative.';
    }
    if (index === 4 && !this.consentGiven()) {
      return 'Please confirm the declaration to submit.';
    }
    return null;
  }

  private markStepTouched(index: number): void {
    const controls =
      index === 0
        ? ['productId', 'amount', 'tenureMonths', 'purpose']
        : index === 1
          ? ['employmentType', 'monthlyIncome', 'coApplicantIncome']
          : [];
    controls.forEach((c) => this.form.get(c)?.markAsTouched());
  }

  // ---------- Product / sliders ----------

  protected selectProduct(p: LoanProduct): void {
    const v = this.form.getRawValue();
    this.form.patchValue({
      productId: p.id,
      amount: clamp(v.amount, p.minAmount, p.maxAmount),
      tenureMonths: clamp(v.tenureMonths, p.minTenureMonths, p.maxTenureMonths),
    });
    this.stepError.set(null);
  }

  protected productIcon(p: LoanProduct): string {
    return PRODUCT_ICON[p.name] ?? 'account_balance_wallet';
  }

  protected amountStep(p: LoanProduct | null): number {
    if (!p) return 1000;
    const span = p.maxAmount - p.minAmount;
    return span > 5_000_000 ? 50_000 : span > 1_000_000 ? 10_000 : 5_000;
  }

  private fill(value: number, min?: number, max?: number): string {
    if (min === undefined || max === undefined || max <= min) return '50%';
    return `${Math.min(100, Math.max(0, ((value - min) / (max - min)) * 100))}%`;
  }

  // ---------- Draft persistence ----------

  protected saveDraft(after?: () => void): void {
    if (!this.selectedProduct()) {
      this.stepError.set('Choose a loan product before saving.');
      return;
    }
    const body = this.requestBody();
    this.saving.set(true);
    const id = this.appId();
    const call = id ? this.loans.update(id, body) : this.loans.create(body);
    call.subscribe({
      next: (detail) => {
        this.saving.set(false);
        const created = !id;
        this.applyDetail(detail);
        if (created) {
          // Keep the URL resumable without re-creating the component
          this.location.replaceState(`/apply/${detail.id}`);
          this.toast.success(`Draft ${detail.applicationNumber} saved`);
        } else if (!after) {
          this.toast.success('Draft saved');
        }
        after?.();
      },
      error: (err: unknown) => {
        this.saving.set(false);
        this.stepError.set(apiMessage(err, 'Could not save your application'));
      },
    });
  }

  private requestBody(): LoanApplicationRequest {
    const v = this.form.getRawValue();
    return {
      productId: v.productId,
      amount: Number(v.amount),
      tenureMonths: Number(v.tenureMonths),
      purpose: v.purpose || null,
      employmentType: v.employmentType || null,
      employerName: v.employerName || null,
      monthlyIncome: Number(v.monthlyIncome),
      coApplicantIncome: Number(v.coApplicantIncome) || 0,
    };
  }

  private loadDraft(id: number): void {
    this.loadingDraft.set(true);
    this.loans.get(id).subscribe({
      next: (detail) => {
        this.loadingDraft.set(false);
        if (detail.status !== 'DRAFT' && detail.status !== 'MORE_INFO_REQUIRED') {
          void this.router.navigate(['/applications', id], { replaceUrl: true });
          return;
        }
        this.applyDetail(detail);
        this.form.patchValue({
          productId: detail.product.id,
          amount: detail.amount,
          tenureMonths: detail.tenureMonths,
          purpose: detail.purpose ?? '',
          employmentType: detail.employmentType ?? '',
          employerName: detail.employerName ?? '',
          monthlyIncome: detail.applicant.monthlyIncome ?? this.form.getRawValue().monthlyIncome,
          coApplicantIncome: detail.coApplicantIncome ?? 0,
        });
        // Resume where it makes sense: statement step if nothing analysed yet, else review
        this.step.set(detail.fairScore ? 4 : 2);
      },
      error: (err: unknown) => {
        this.loadingDraft.set(false);
        this.toast.error(apiMessage(err, 'Could not load that application'));
        void this.router.navigate(['/applications']);
      },
    });
  }

  private applyDetail(detail: LoanDetail): void {
    this.appId.set(detail.id);
    this.detail.set(detail);
    this.fairScore.set(detail.fairScore);
    this.documents.set(detail.documents ?? []);
  }

  private applyQueryPrefill(products: LoanProduct[]): void {
    const q = this.route.snapshot.queryParamMap;
    const productId = Number(q.get('productId'));
    const product = products.find((p) => p.id === productId && p.active);
    if (product) {
      this.selectProduct(product);
    }
    const amount = Number(q.get('amount'));
    const tenure = Number(q.get('tenure'));
    const co = Number(q.get('coApplicantIncome'));
    this.form.patchValue({
      ...(amount ? { amount } : {}),
      ...(tenure ? { tenureMonths: tenure } : {}),
      ...(co ? { coApplicantIncome: co } : {}),
    });
    if (product && amount) {
      this.toast.info('We pre-filled the plan you picked. Review and continue.');
    }
  }

  // ---------- Statement ----------

  protected startConsent(): void {
    this.aaPhase.set('consent');
  }

  protected approveConsent(): void {
    const id = this.appId();
    const handle = this.aaHandle().trim().toLowerCase();
    if (!id || !handle) return;
    this.aaPhase.set('fetching');
    this.aaProgress.set(0);
    const ticker = setInterval(() => this.aaProgress.update((p) => Math.min(3, p + 1)), 650);
    this.loans.fetchFromAccountAggregator(id, handle).subscribe({
      next: (score) => {
        setTimeout(() => {
          clearInterval(ticker);
          this.aaProgress.set(4);
          this.fairScore.set(score);
          this.aaPhase.set('done');
          this.toast.success(`FairScore ready: ${score.score}`);
          this.refreshDetail();
        }, 900);
      },
      error: (err: unknown) => {
        clearInterval(ticker);
        this.aaPhase.set('consent');
        this.toast.error(apiMessage(err, 'Could not fetch statements from that account'));
      },
    });
  }

  protected onStatementFile(event: Event): void {
    const file = (event.target as HTMLInputElement).files?.[0];
    (event.target as HTMLInputElement).value = '';
    if (file) this.uploadStatement(file);
  }

  protected onDrop(event: DragEvent, kind: 'statement' | 'doc'): void {
    event.preventDefault();
    this.dragOver.set(null);
    const file = event.dataTransfer?.files?.[0];
    if (!file) return;
    if (kind === 'statement') this.uploadStatement(file);
    else this.uploadDocument(file);
  }

  protected onDragOver(event: DragEvent, kind: 'statement' | 'doc'): void {
    event.preventDefault();
    this.dragOver.set(kind);
  }

  private uploadStatement(file: File): void {
    const id = this.appId();
    if (!id) return;
    if (!file.name.toLowerCase().endsWith('.csv')) {
      this.statementErrors.set(['Upload the statement as a CSV file (Date, Description, Debit, Credit, Balance).']);
      return;
    }
    if (file.size > 5 * 1024 * 1024) {
      this.statementErrors.set(['The file is larger than 5 MB.']);
      return;
    }
    this.uploadingStatement.set(true);
    this.statementErrors.set([]);
    this.loans.uploadStatement(id, file).subscribe({
      next: (score) => {
        this.uploadingStatement.set(false);
        this.fairScore.set(score);
        this.toast.success(`Statement analysed. FairScore ${score.score}`);
        this.refreshDetail();
      },
      error: (err: unknown) => {
        this.uploadingStatement.set(false);
        const details = apiDetails(err);
        this.statementErrors.set(details.length ? details.slice(0, 5) : [apiMessage(err, 'We could not read that statement')]);
      },
    });
  }

  // ---------- Documents ----------

  protected onDocFile(event: Event): void {
    const file = (event.target as HTMLInputElement).files?.[0];
    (event.target as HTMLInputElement).value = '';
    if (file) this.uploadDocument(file);
  }

  private uploadDocument(file: File): void {
    const id = this.appId();
    if (!id) return;
    if (file.size > 5 * 1024 * 1024) {
      this.toast.error('Documents must be 5 MB or smaller.');
      return;
    }
    this.uploadingDoc.set(true);
    this.loans.uploadDocument(id, file).subscribe({
      next: (doc) => {
        this.uploadingDoc.set(false);
        this.documents.update((list) => [...list, doc]);
        this.toast.success(`${doc.fileName} uploaded`);
      },
      error: (err: unknown) => {
        this.uploadingDoc.set(false);
        this.toast.error(apiMessage(err, 'Upload failed. Use PDF, JPG or PNG.'));
      },
    });
  }

  // ---------- Submit ----------

  protected submit(): void {
    const error = this.validateStep(4);
    if (error) {
      this.stepError.set(error);
      return;
    }
    const id = this.appId();
    if (!id) return;
    this.submitting.set(true);
    // Save the latest edits first, then submit
    this.loans.update(id, this.requestBody()).pipe(switchMap(() => this.loans.act(id, 'SUBMIT'))).subscribe({
      next: (detail) => {
        this.submitting.set(false);
        this.toast.success(`${detail.applicationNumber} submitted. We'll keep you posted.`);
        void this.router.navigate(['/applications', detail.id], { queryParams: { submitted: 1 } });
      },
      error: (err: unknown) => {
        this.submitting.set(false);
        this.stepError.set(apiMessage(err, 'Could not submit your application'));
      },
    });
  }

  private refreshDetail(): void {
    const id = this.appId();
    if (id) this.loans.get(id).subscribe((d) => this.applyDetail(d));
  }

  protected employmentLabel(t: EmploymentType | ''): string {
    return t ? EMPLOYMENT_LABEL[t] : '—';
  }
}

function clamp(v: number, min: number, max: number): number {
  return Math.min(max, Math.max(min, v));
}
