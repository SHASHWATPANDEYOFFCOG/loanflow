import { EmploymentType, LoanStatus, Role, ScoreBand } from './models';

type Tone = 'blue' | 'green' | 'amber' | 'red' | 'violet' | 'cyan' | 'gray' | 'navy';

export interface StatusMeta {
  label: string;
  tone: Tone;
  icon: string;
  applicantHint: string;
}

export const STATUS_META: Record<LoanStatus, StatusMeta> = {
  DRAFT: { label: 'Draft', tone: 'gray', icon: 'edit_note', applicantHint: 'Finish and submit your application' },
  SUBMITTED: { label: 'Submitted', tone: 'blue', icon: 'send', applicantHint: 'Waiting for a loan officer' },
  UNDER_REVIEW: { label: 'Under review', tone: 'violet', icon: 'manage_search', applicantHint: 'An officer is reviewing it' },
  MORE_INFO_REQUIRED: {
    label: 'Info needed',
    tone: 'amber',
    icon: 'help',
    applicantHint: 'Update your application and resubmit',
  },
  OFFICER_APPROVED: { label: 'Officer approved', tone: 'cyan', icon: 'verified', applicantHint: 'Approved by the officer' },
  MANAGER_APPROVED: { label: 'Manager approved', tone: 'green', icon: 'task_alt', applicantHint: 'Approved, awaiting disbursal' },
  DISBURSED: { label: 'Disbursed', tone: 'navy', icon: 'payments', applicantHint: 'Funds have been sent' },
  REJECTED: { label: 'Rejected', tone: 'red', icon: 'block', applicantHint: 'See why and how to improve' },
};

export const ALL_STATUSES = Object.keys(STATUS_META) as LoanStatus[];

export interface BandMeta {
  label: string;
  tone: Tone;
  color: string;
  soft: string;
  range: string;
}

export const BAND_META: Record<ScoreBand, BandMeta> = {
  EXCELLENT: { label: 'Excellent', tone: 'green', color: '#059669', soft: '#ECFDF5', range: '800–900' },
  GOOD: { label: 'Good', tone: 'blue', color: '#1E4FD8', soft: '#F1F5FF', range: '700–799' },
  FAIR: { label: 'Fair', tone: 'amber', color: '#D97706', soft: '#FFFBEB', range: '600–699' },
  RISKY: { label: 'Risky', tone: 'red', color: '#DC2626', soft: '#FEF2F2', range: '300–599' },
};

export const ROLE_LABEL: Record<Role, string> = {
  APPLICANT: 'Applicant',
  LOAN_OFFICER: 'Loan officer',
  MANAGER: 'Manager',
  ADMIN: 'Administrator',
};

export const EMPLOYMENT_LABEL: Record<EmploymentType, string> = {
  SALARIED: 'Salaried',
  SELF_EMPLOYED: 'Self-employed',
  GIG_WORKER: 'Gig worker',
  BUSINESS_OWNER: 'Business owner',
  STUDENT: 'Student',
  FREELANCER: 'Freelancer',
};

export const CATEGORY_LABEL: Record<string, string> = {
  SALARY: 'Salary',
  GIG_INCOME: 'Gig payouts',
  UPI_INCOME: 'UPI income',
  RENT: 'Rent',
  UTILITY: 'Utilities',
  EMI: 'Existing EMIs',
  SAVINGS_INVESTMENT: 'Savings & SIPs',
  BETTING: 'Betting & gaming',
  BOUNCE_PENALTY: 'Bounce charges',
  OTHER: 'Other spends',
};

const inr0 = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 });
const inr2 = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});
const num = new Intl.NumberFormat('en-IN');

/** ₹ with Indian digit grouping (₹12,50,000). */
export function formatInr(value: number | null | undefined, decimals = false): string {
  if (value === null || value === undefined || Number.isNaN(value)) {
    return '—';
  }
  return (decimals ? inr2 : inr0).format(value);
}

/** Compact Indian notation: ₹8.5L, ₹1.2Cr. */
export function formatInrCompact(value: number | null | undefined): string {
  if (value === null || value === undefined) {
    return '—';
  }
  const abs = Math.abs(value);
  if (abs >= 1e7) return `₹${trim(value / 1e7)}Cr`;
  if (abs >= 1e5) return `₹${trim(value / 1e5)}L`;
  if (abs >= 1e3) return `₹${trim(value / 1e3)}K`;
  return `₹${num.format(Math.round(value))}`;
}

function trim(v: number): string {
  return (Math.round(v * 100) / 100).toString();
}

export function formatNumber(value: number | null | undefined): string {
  return value === null || value === undefined ? '—' : num.format(value);
}

export function formatPct(ratio: number | null | undefined, digits = 0): string {
  if (ratio === null || ratio === undefined) return '—';
  return `${(ratio * 100).toFixed(digits)}%`;
}

export function formatHours(hours: number | null | undefined): string {
  if (hours === null || hours === undefined) return '—';
  if (hours < 1) return `${Math.round(hours * 60)}m`;
  if (hours < 48) return `${hours.toFixed(hours < 10 ? 1 : 0)}h`;
  return `${(hours / 24).toFixed(1)}d`;
}

export function formatTenure(months: number): string {
  if (months < 12) return `${months} mo`;
  const y = Math.floor(months / 12);
  const m = months % 12;
  return m ? `${y}y ${m}m` : `${y} yr${y > 1 ? 's' : ''}`;
}

const dateFmt = new Intl.DateTimeFormat('en-IN', { day: 'numeric', month: 'short', year: 'numeric' });
const dateTimeFmt = new Intl.DateTimeFormat('en-IN', {
  day: 'numeric',
  month: 'short',
  hour: 'numeric',
  minute: '2-digit',
});

export function formatDate(iso: string | null | undefined): string {
  return iso ? dateFmt.format(new Date(iso)) : '—';
}

export function formatDateTime(iso: string | null | undefined): string {
  return iso ? dateTimeFmt.format(new Date(iso)) : '—';
}

/** "3h ago", "in 2d". */
export function relativeTime(iso: string | null | undefined, now = Date.now()): string {
  if (!iso) return '—';
  const diff = new Date(iso).getTime() - now;
  const abs = Math.abs(diff);
  const minutes = Math.round(abs / 60000);
  let text: string;
  if (minutes < 1) return 'just now';
  if (minutes < 60) text = `${minutes}m`;
  else if (minutes < 60 * 48) text = `${Math.round(minutes / 60)}h`;
  else text = `${Math.round(minutes / 1440)}d`;
  return diff < 0 ? `${text} ago` : `in ${text}`;
}

/** Client-side EMI (reducing balance), matching the server's EmiCalculator for instant previews. */
export function calculateEmi(principal: number, annualRate: number, months: number): number {
  if (!principal || !months || principal <= 0 || months <= 0) return 0;
  const r = annualRate / 12 / 100;
  if (r === 0) return round2(principal / months);
  const f = Math.pow(1 + r, months);
  return round2((principal * r * f) / (f - 1));
}

export function round2(v: number): number {
  return Math.round(v * 100) / 100;
}

export function humanize(value: string | null | undefined): string {
  if (!value) return '';
  return value
    .toLowerCase()
    .split('_')
    .map((w, i) => (i === 0 ? w.charAt(0).toUpperCase() + w.slice(1) : w))
    .join(' ');
}

export function fileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(0)} KB`;
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`;
}
