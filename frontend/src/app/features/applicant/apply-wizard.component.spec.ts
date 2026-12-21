import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideLocationMocks } from '@angular/common/testing';
import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { provideRouter } from '@angular/router';
import { LoanDetail, LoanProduct } from '../../core/models';
import { ApplyWizardComponent } from './apply-wizard.component';

const PERSONAL: LoanProduct = {
  id: 2,
  name: 'Personal Loan',
  description: 'Unsecured personal loan',
  interestRate: 12.5,
  minAmount: 50000,
  maxAmount: 2500000,
  minTenureMonths: 12,
  maxTenureMonths: 60,
  active: true,
};

function draft(overrides: Partial<LoanDetail> = {}): LoanDetail {
  return {
    id: 41,
    applicationNumber: 'LN-2026-000041',
    status: 'DRAFT',
    product: PERSONAL,
    amount: 300000,
    tenureMonths: 36,
    interestRate: 12.5,
    emi: 10036.09,
    purpose: null,
    employmentType: 'GIG_WORKER',
    employerName: 'Swiggy',
    coApplicantIncome: 0,
    riskScore: 40,
    applicant: { id: 7, fullName: 'Arjun Nair', email: 'arjun@test.in', phone: null, monthlyIncome: 22000 },
    assignedOfficer: null,
    fairScore: null,
    rejectionReason: null,
    statement: null,
    documents: [],
    eligibility: null,
    requiresManagerApproval: false,
    allowedActions: ['SUBMIT'],
    createdAt: '2026-12-01T10:00:00Z',
    submittedAt: null,
    decidedAt: null,
    statusChangedAt: null,
    expectedDecisionAt: null,
    slaDueAt: null,
    slaBreached: false,
    ...overrides,
  };
}

describe('ApplyWizardComponent (multi-step form)', () => {
  let fixture: ComponentFixture<ApplyWizardComponent>;
  let component: ApplyWizardComponent;
  let http: HttpTestingController;

  const el = () => fixture.nativeElement as HTMLElement;
  const q = (testId: string) => el().querySelector<HTMLElement>(`[data-testid="${testId}"]`);
  const clickNext = () => {
    q('next')!.click();
    fixture.detectChanges();
  };

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      imports: [ApplyWizardComponent],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([]), provideLocationMocks(), provideNoopAnimations()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ApplyWizardComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    http.expectOne('/api/products').flush([PERSONAL]);
    fixture.detectChanges();
  });

  afterEach(() => {
    // Debounced eligibility checks are incidental to these tests
    http.match((r) => r.url === '/api/loans/eligibility').forEach((r) => r.flush(null));
  });

  it('starts on the loan details step with the products listed', () => {
    expect(component.step()).toBe(0);
    expect(q('step-loan')).not.toBeNull();
    expect(q('product-2')?.textContent).toContain('Personal Loan');
  });

  it('blocks Continue until a product is chosen', () => {
    clickNext();
    expect(component.step()).toBe(0);
    expect(q('step-error')?.textContent).toContain('Choose a loan product');
  });

  it('enforces the product amount range', () => {
    q('product-2')!.click();
    fixture.detectChanges();
    component.form.controls.amount.setValue(10_000);
    clickNext();
    expect(component.step()).toBe(0);
    expect(q('step-error')?.textContent).toContain('amount must be between');
  });

  it('clamps amount and tenure into range when a product is selected', () => {
    component.form.patchValue({ amount: 99_000_000, tenureMonths: 400 });
    q('product-2')!.click();
    fixture.detectChanges();
    expect(component.form.controls.amount.value).toBe(2_500_000);
    expect(component.form.controls.tenureMonths.value).toBe(60);
  });

  it('moves to "About you" and requires an employment type', () => {
    q('product-2')!.click();
    fixture.detectChanges();
    clickNext();
    expect(component.step()).toBe(1);
    expect(q('step-you')).not.toBeNull();

    clickNext();
    expect(component.step()).toBe(1);
    expect(q('step-error')?.textContent).toContain('how you earn');
  });

  it('saves a draft before the statement step and resumes with its id', fakeAsync(() => {
    q('product-2')!.click();
    fixture.detectChanges();
    clickNext();
    component.form.patchValue({ employmentType: 'GIG_WORKER', monthlyIncome: 22000, amount: 300000, tenureMonths: 36 });
    clickNext();

    const req = http.expectOne((r) => r.method === 'POST' && r.url === '/api/loans');
    expect(req.request.body).toEqual(
      jasmine.objectContaining({ productId: 2, amount: 300000, tenureMonths: 36, employmentType: 'GIG_WORKER', monthlyIncome: 22000 }),
    );
    req.flush(draft());
    tick();
    fixture.detectChanges();

    expect(component.appId()).toBe(41);
    expect(component.step()).toBe(2);
    expect(q('step-statement')).not.toBeNull();
    tick(500);
  }));

  it('updates an existing draft instead of creating another', fakeAsync(() => {
    q('product-2')!.click();
    fixture.detectChanges();
    clickNext();
    component.form.patchValue({ employmentType: 'SALARIED', monthlyIncome: 65000 });
    clickNext();
    http.expectOne((r) => r.method === 'POST' && r.url === '/api/loans').flush(draft());
    tick();

    component.step.set(1);
    fixture.detectChanges();
    clickNext();
    http.expectOne((r) => r.method === 'PUT' && r.url === '/api/loans/41').flush(draft());
    tick();
    expect(component.step()).toBe(2);
    tick(500);
  }));

  it('requires the declaration on the review step', () => {
    expect(component.validateStep(4)).toContain('confirm the declaration');
  });
});
