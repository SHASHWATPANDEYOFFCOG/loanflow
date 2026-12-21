import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, shareReplay, tap } from 'rxjs';
import {
  ApplicantSummary,
  CreateStaffRequest,
  DashboardStats,
  DocumentInfo,
  Eligibility,
  EmiResponse,
  FairScore,
  LoanApplicationRequest,
  LoanDetail,
  LoanProduct,
  LoanProductRequest,
  LoanStatus,
  LoanSummary,
  Notification,
  PageResponse,
  PathToYes,
  RejectionReason,
  ReviewQueueQuery,
  Role,
  ScoreAudit,
  SlaCheckResult,
  SlaOverview,
  StatusHistory,
  TransitionRequest,
  User,
  WhatIfRequest,
  WhatIfResponse,
  WorkflowAction,
} from './models';

/** Builds HttpParams, skipping null/undefined/empty values and expanding arrays. */
export function toParams(query: object): HttpParams {
  let params = new HttpParams();
  for (const [key, value] of Object.entries(query)) {
    if (value === null || value === undefined || value === '') {
      continue;
    }
    if (Array.isArray(value)) {
      value.forEach((v) => (params = params.append(key, String(v))));
    } else {
      params = params.set(key, String(value));
    }
  }
  return params;
}

const ACTION_PATH: Record<WorkflowAction, string> = {
  SUBMIT: 'submit',
  PICK_UP: 'pick-up',
  APPROVE: 'approve',
  REJECT: 'reject',
  REQUEST_INFO: 'request-info',
  DISBURSE: 'disburse',
};

@Injectable({ providedIn: 'root' })
export class LoanService {
  private readonly http = inject(HttpClient);
  private products$?: Observable<LoanProduct[]>;

  products(): Observable<LoanProduct[]> {
    this.products$ ??= this.http.get<LoanProduct[]>('/api/products').pipe(shareReplay({ bufferSize: 1, refCount: false }));
    return this.products$;
  }

  invalidateProducts(): void {
    this.products$ = undefined;
  }

  emi(principal: number, rate: number, tenure: number): Observable<EmiResponse> {
    return this.http.get<EmiResponse>('/api/loans/emi', { params: toParams({ principal, rate, tenure }) });
  }

  eligibility(amount: number, rate: number, tenure: number, monthlyIncome?: number | null): Observable<Eligibility> {
    return this.http.get<Eligibility>('/api/loans/eligibility', {
      params: toParams({ amount, rate, tenure, monthlyIncome }),
    });
  }

  create(body: LoanApplicationRequest): Observable<LoanDetail> {
    return this.http.post<LoanDetail>('/api/loans', body);
  }

  update(id: number, body: LoanApplicationRequest): Observable<LoanDetail> {
    return this.http.put<LoanDetail>(`/api/loans/${id}`, body);
  }

  get(id: number): Observable<LoanDetail> {
    return this.http.get<LoanDetail>(`/api/loans/${id}`);
  }

  mine(query: { status?: LoanStatus[]; q?: string; page?: number; size?: number; sort?: string } = {}): Observable<
    PageResponse<LoanSummary>
  > {
    return this.http.get<PageResponse<LoanSummary>>('/api/loans/my', { params: toParams(query) });
  }

  summary(): Observable<ApplicantSummary> {
    return this.http.get<ApplicantSummary>('/api/loans/my/summary');
  }

  history(id: number): Observable<StatusHistory[]> {
    return this.http.get<StatusHistory[]>(`/api/loans/${id}/history`);
  }

  act(id: number, action: WorkflowAction, body?: TransitionRequest): Observable<LoanDetail> {
    return this.http.post<LoanDetail>(`/api/loans/${id}/${ACTION_PATH[action]}`, body ?? null);
  }

  uploadDocument(id: number, file: File): Observable<DocumentInfo> {
    const form = new FormData();
    form.append('file', file);
    return this.http.post<DocumentInfo>(`/api/loans/${id}/documents`, form);
  }

  uploadStatement(id: number, file: File): Observable<FairScore> {
    const form = new FormData();
    form.append('file', file);
    return this.http.post<FairScore>(`/api/loans/${id}/statement`, form);
  }

  fetchFromAccountAggregator(id: number, accountHandle: string): Observable<FairScore> {
    return this.http.post<FairScore>(`/api/loans/${id}/statement/account-aggregator`, { accountHandle, consent: true });
  }

  fairScore(id: number): Observable<FairScore> {
    return this.http.get<FairScore>(`/api/loans/${id}/fairscore`);
  }

  pathToYes(id: number): Observable<PathToYes> {
    return this.http.get<PathToYes>(`/api/loans/${id}/path-to-yes`);
  }

  whatIf(body: WhatIfRequest): Observable<WhatIfResponse> {
    return this.http.post<WhatIfResponse>('/api/fairscore/what-if', body);
  }

  downloadDocument(id: number): Observable<Blob> {
    return this.http.get(`/api/documents/${id}/download`, { responseType: 'blob' });
  }
}

@Injectable({ providedIn: 'root' })
export class ReviewService {
  private readonly http = inject(HttpClient);
  private reasons$?: Observable<RejectionReason[]>;

  queue(query: ReviewQueueQuery): Observable<PageResponse<LoanSummary>> {
    return this.http.get<PageResponse<LoanSummary>>('/api/review-queue', { params: toParams(query) });
  }

  rejectionReasons(): Observable<RejectionReason[]> {
    this.reasons$ ??= this.http.get<RejectionReason[]>('/api/rejection-reasons').pipe(shareReplay(1));
    return this.reasons$;
  }
}

@Injectable({ providedIn: 'root' })
export class OpsService {
  private readonly http = inject(HttpClient);

  dashboard(): Observable<DashboardStats> {
    return this.http.get<DashboardStats>('/api/dashboard/stats');
  }

  slaOverview(): Observable<SlaOverview> {
    return this.http.get<SlaOverview>('/api/sla/overview');
  }

  slaApplications(filter: 'breached' | 'due-soon' | 'open', page = 0, size = 10): Observable<PageResponse<LoanSummary>> {
    return this.http.get<PageResponse<LoanSummary>>('/api/sla/applications', {
      params: toParams({ filter, page, size, sort: 'slaDueAt,asc' }),
    });
  }

  runSlaCheck(): Observable<SlaCheckResult> {
    return this.http.post<SlaCheckResult>('/api/sla/check', null);
  }
}

@Injectable({ providedIn: 'root' })
export class AdminApi {
  private readonly http = inject(HttpClient);

  products(): Observable<LoanProduct[]> {
    return this.http.get<LoanProduct[]>('/api/admin/products');
  }

  createProduct(body: LoanProductRequest): Observable<LoanProduct> {
    return this.http.post<LoanProduct>('/api/admin/products', body);
  }

  updateProduct(id: number, body: LoanProductRequest): Observable<LoanProduct> {
    return this.http.put<LoanProduct>(`/api/admin/products/${id}`, body);
  }

  deactivateProduct(id: number): Observable<LoanProduct> {
    return this.http.delete<LoanProduct>(`/api/admin/products/${id}`);
  }

  users(query: { q?: string; role?: Role | null; page?: number; size?: number }): Observable<PageResponse<User>> {
    return this.http.get<PageResponse<User>>('/api/admin/users', { params: toParams({ ...query, sort: 'createdAt,desc' }) });
  }

  createStaff(body: CreateStaffRequest): Observable<User> {
    return this.http.post<User>('/api/admin/users', body);
  }

  changeRole(id: number, role: Role): Observable<User> {
    return this.http.put<User>(`/api/admin/users/${id}/role`, { role });
  }

  setEnabled(id: number, enabled: boolean): Observable<User> {
    return this.http.put<User>(`/api/admin/users/${id}/status`, { enabled });
  }

  scoreAudit(page = 0, size = 15): Observable<PageResponse<ScoreAudit>> {
    return this.http.get<PageResponse<ScoreAudit>>('/api/admin/audit/scores', {
      params: toParams({ page, size }),
    });
  }

  transitionAudit(page = 0, size = 15): Observable<PageResponse<StatusHistory>> {
    return this.http.get<PageResponse<StatusHistory>>('/api/admin/audit/transitions', {
      params: toParams({ page, size }),
    });
  }
}

@Injectable({ providedIn: 'root' })
export class NotificationService {
  private readonly http = inject(HttpClient);
  readonly unread = signal(0);

  list(page = 0, size = 8): Observable<PageResponse<Notification>> {
    return this.http.get<PageResponse<Notification>>('/api/notifications', {
      params: toParams({ page, size }),
    });
  }

  refreshUnread(): Observable<{ count: number }> {
    return this.http
      .get<{ count: number }>('/api/notifications/unread-count')
      .pipe(tap((r) => this.unread.set(r.count ?? 0)));
  }

  markRead(id: number): Observable<Notification> {
    return this.http
      .post<Notification>(`/api/notifications/${id}/read`, null)
      .pipe(tap(() => this.unread.update((n) => Math.max(0, n - 1))));
  }

  markAllRead(): Observable<unknown> {
    return this.http.post('/api/notifications/read-all', null).pipe(tap(() => this.unread.set(0)));
  }
}
