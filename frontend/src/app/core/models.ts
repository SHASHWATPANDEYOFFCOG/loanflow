// Typed mirrors of the backend DTOs (com.loanflow.dto). BigDecimal arrives as number, Instant as ISO string.

export type Role = 'APPLICANT' | 'LOAN_OFFICER' | 'MANAGER' | 'ADMIN';
export type LoanStatus =
  | 'DRAFT'
  | 'SUBMITTED'
  | 'UNDER_REVIEW'
  | 'MORE_INFO_REQUIRED'
  | 'OFFICER_APPROVED'
  | 'MANAGER_APPROVED'
  | 'DISBURSED'
  | 'REJECTED';
export type ScoreBand = 'EXCELLENT' | 'GOOD' | 'FAIR' | 'RISKY';
export type EmploymentType = 'SALARIED' | 'SELF_EMPLOYED' | 'GIG_WORKER' | 'BUSINESS_OWNER' | 'STUDENT' | 'FREELANCER';
export type WorkflowAction = 'SUBMIT' | 'PICK_UP' | 'APPROVE' | 'REJECT' | 'REQUEST_INFO' | 'DISBURSE';
export type StatementSource = 'UPLOAD' | 'ACCOUNT_AGGREGATOR';

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface ApiError {
  timestamp: string;
  status: number;
  error: string;
  code: string;
  message: string;
  path: string;
  fieldErrors?: Record<string, string> | null;
  details?: string[] | null;
}

export interface User {
  id: number;
  fullName: string;
  email: string;
  role: Role;
  monthlyIncome: number | null;
  phone: string | null;
  enabled: boolean;
  createdAt: string;
}

export interface AuthResponse {
  token: string;
  expiresAt: string;
  user: User;
}

export interface RegisterRequest {
  fullName: string;
  email: string;
  password: string;
  monthlyIncome: number;
  phone?: string;
}

export interface LoanProduct {
  id: number;
  name: string;
  description: string | null;
  interestRate: number;
  minAmount: number;
  maxAmount: number;
  minTenureMonths: number;
  maxTenureMonths: number;
  active: boolean;
}

export type LoanProductRequest = Omit<LoanProduct, 'id'>;

export interface EmiScheduleRow {
  month: number;
  emi: number;
  principal: number;
  interest: number;
  balance: number;
}

export interface EmiResponse {
  principal: number;
  annualRate: number;
  tenureMonths: number;
  emi: number;
  totalInterest: number;
  totalPayment: number;
  schedule: EmiScheduleRow[];
}

export interface Eligibility {
  eligible: boolean;
  emi: number;
  monthlyIncome: number;
  maxAllowedEmi: number;
  emiToIncomeRatio: number;
  riskScore: number;
  riskLevel: string;
  message: string;
}

export interface LoanApplicationRequest {
  productId: number;
  amount: number;
  tenureMonths: number;
  purpose?: string | null;
  employmentType?: EmploymentType | null;
  employerName?: string | null;
  coApplicantIncome?: number | null;
  monthlyIncome?: number | null;
}

export interface LoanSummary {
  id: number;
  applicationNumber: string;
  applicantId: number;
  applicantName: string;
  productName: string;
  amount: number;
  tenureMonths: number;
  emi: number | null;
  status: LoanStatus;
  fairScore: number | null;
  fairScoreBand: ScoreBand | null;
  riskScore: number | null;
  assignedOfficerId: number | null;
  assignedOfficerName: string | null;
  createdAt: string;
  submittedAt: string | null;
  expectedDecisionAt: string | null;
  slaDueAt: string | null;
  slaBreached: boolean | null;
}

export interface Applicant {
  id: number;
  fullName: string;
  email: string;
  phone: string | null;
  monthlyIncome: number | null;
}

export interface UserRef {
  id: number;
  fullName: string;
}

export interface DocumentInfo {
  id: number;
  fileName: string;
  fileType: string;
  fileSize: number;
  uploadedAt: string;
}

export interface StatementSummary {
  id: number;
  fileName: string;
  source: StatementSource;
  periodFrom: string | null;
  periodTo: string | null;
  transactionCount: number;
  uploadedAt: string;
  categoryTotals: Record<string, number>;
}

export interface RejectionReason {
  code: string;
  officerText: string;
  applicantFriendlyText: string;
  improvementTip: string;
}

export interface Factor {
  key: string;
  name: string;
  rawValue: number;
  displayValue: string;
  contribution: number;
  impact: 'POSITIVE' | 'NEGATIVE' | 'NEUTRAL';
  reason: string;
}

export interface MonthlyCashFlow {
  month: string;
  income: number;
  spend: number;
  billsPaid: boolean;
  bounces: number;
}

export interface CashFlowSignals {
  averageMonthlyIncome: number;
  averageMonthlySpend: number;
  averageMonthlyExistingEmi: number;
  incomeCoefficientOfVariation: number;
  incomeMonths: number;
  observedMonths: number;
  billPaymentMonths: number;
  savingsRatio: number;
  existingEmiBurden: number;
  bounceCount: number;
  riskySpendRatio: number;
  months: MonthlyCashFlow[];
}

export interface FairScore {
  score: number;
  band: ScoreBand;
  neutralScore: number;
  modelVersion: string;
  inputHash: string;
  computedAt: string;
  summary: string;
  recommendation: 'APPROVE' | 'REVIEW' | 'DECLINE';
  factors: Factor[];
  topPositive: Factor[];
  topNegative: Factor[];
  signals: CashFlowSignals | null;
  excludedAttributes: string[];
}

export interface LoanDetail {
  id: number;
  applicationNumber: string;
  status: LoanStatus;
  product: LoanProduct;
  amount: number;
  tenureMonths: number;
  interestRate: number;
  emi: number | null;
  purpose: string | null;
  employmentType: EmploymentType | null;
  employerName: string | null;
  coApplicantIncome: number | null;
  riskScore: number | null;
  applicant: Applicant;
  assignedOfficer: UserRef | null;
  fairScore: FairScore | null;
  rejectionReason: RejectionReason | null;
  statement: StatementSummary | null;
  documents: DocumentInfo[];
  eligibility: Eligibility | null;
  requiresManagerApproval: boolean;
  allowedActions: WorkflowAction[];
  createdAt: string;
  submittedAt: string | null;
  decidedAt: string | null;
  statusChangedAt: string | null;
  expectedDecisionAt: string | null;
  slaDueAt: string | null;
  slaBreached: boolean;
}

export interface StatusHistory {
  id: number;
  applicationId: number;
  applicationNumber: string;
  fromStatus: LoanStatus | null;
  toStatus: LoanStatus;
  changedByName: string | null;
  changedByRole: Role | null;
  comment: string | null;
  changedAt: string;
}

export interface TransitionRequest {
  comment: string;
  reasonCode?: string | null;
}

export interface PathToYesOption {
  type: 'MAX_AMOUNT' | 'MIN_TENURE' | 'CO_APPLICANT';
  title: string;
  description: string;
  available: boolean;
  amount: number | null;
  tenureMonths: number;
  coApplicantIncome: number | null;
  emi: number | null;
  emiToIncomeRatio: number | null;
  eligible: boolean;
  estimatedScore: number | null;
  estimatedBand: ScoreBand | null;
}

export interface PathToYes {
  currentlyEligible: boolean;
  requestedAmount: number;
  requestedTenureMonths: number;
  currentEmi: number;
  monthlyIncome: number;
  maxAllowedEmi: number;
  interestRate: number;
  options: PathToYesOption[];
}

export interface WhatIfRequest {
  applicationId: number;
  amount: number;
  tenureMonths: number;
  coApplicantIncome?: number | null;
}

export interface WhatIfResponse {
  emi: number;
  totalInterest: number;
  totalPayment: number;
  monthlyIncome: number;
  maxAllowedEmi: number;
  emiToIncomeRatio: number;
  eligible: boolean;
  score: number | null;
  band: ScoreBand | null;
  scoreDelta: number | null;
}

export interface ApplicantSummary {
  total: number;
  drafts: number;
  inProgress: number;
  approved: number;
  rejected: number;
  approvedAmount: number;
  latestFairScore: number | null;
  latestBand: ScoreBand | null;
  latestScoredApplicationId: number | null;
  nextExpectedDecisionAt: string | null;
  nextExpectedApplicationNumber: string | null;
}

export interface Notification {
  id: number;
  title: string;
  message: string;
  applicationId: number | null;
  read: boolean;
  createdAt: string;
}

export interface MonthlyCount {
  month: string;
  submitted: number;
  approved: number;
  rejected: number;
}
export interface ProductAmount {
  product: string;
  amount: number;
  count: number;
}
export interface StageDuration {
  status: LoanStatus;
  avgHours: number;
  slaHours: number | null;
}
export interface OfficerWorkload {
  officerId: number;
  name: string;
  active: number;
  breached: number;
}

export interface DashboardStats {
  totalApplications: number;
  countsByStatus: Record<string, number>;
  approvedAmountThisMonth: number;
  approvalRate: number;
  avgProcessingHours: number;
  slaBreaches: number;
  pendingManagerApprovals: number;
  inReview: number;
  applicationsPerMonth: MonthlyCount[];
  amountByProduct: ProductAmount[];
  avgTimePerStage: StageDuration[];
  officerWorkload: OfficerWorkload[];
  generatedAt: string;
}

export interface SlaOverview {
  breached: number;
  dueSoon: number;
  onTrack: number;
  policies: { status: LoanStatus; maxHours: number }[];
  avgTimePerStage: StageDuration[];
  officerWorkload: OfficerWorkload[];
}

export interface SlaCheckResult {
  newlyBreached: number;
  escalated: number;
  reassigned: number;
}

export interface ScoreAudit {
  id: number;
  applicationId: number;
  applicationNumber: string;
  score: number;
  band: ScoreBand;
  modelVersion: string;
  inputHash: string;
  triggerSource: string;
  computedBy: string | null;
  computedAt: string;
}

export interface CreateStaffRequest {
  fullName: string;
  email: string;
  password: string;
  role: Role;
}

export interface ReviewQueueQuery {
  status?: LoanStatus[];
  productId?: number | null;
  minAmount?: number | null;
  maxAmount?: number | null;
  q?: string | null;
  assignedToMe?: boolean;
  unassigned?: boolean;
  slaBreached?: boolean | null;
  page?: number;
  size?: number;
  sort?: string;
}
