import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { NotificationService } from '../../core/api';
import { AuthService } from '../../core/auth.service';
import { Notification, PageResponse } from '../../core/models';
import { LfDateTimePipe, RelTimePipe } from '../../shared/pipes';
import { EmptyStateComponent } from '../../shared/ui';

@Component({
  selector: 'lf-notifications',
  imports: [RelTimePipe, LfDateTimePipe, EmptyStateComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page" style="max-width:860px">
      <header class="page-header">
        <div><div class="eyebrow">Inbox</div><h1>Notifications</h1><p>Every status change on your applications, as it happens. Also sent by email.</p></div>
        @if (notifications.unread() > 0) {
          <div class="actions"><button class="btn" (click)="markAll()"><span class="icon sm">done_all</span> Mark all read</button></div>
        }
      </header>
      <section class="card">
        @for (n of page()?.content ?? []; track n.id) {
          <button class="n-row" [class.unread]="!n.read" (click)="open(n)">
            <span class="icon-chip" [class.green]="n.title.includes('approved') || n.title.includes('disbursed')" [class.red]="n.title.includes('Decision') || n.title.includes('SLA')">
              <span class="icon sm">{{ icon(n) }}</span>
            </span>
            <span class="grow">
              <span class="row-between"><span class="strong small">{{ n.title }}</span><span class="xs subtle" [attr.title]="n.createdAt | lfDateTime">{{ n.createdAt | relTime }}</span></span>
              <span class="small muted d-block">{{ n.message }}</span>
            </span>
            @if (!n.read) { <span class="dot" aria-label="Unread"></span> }
          </button>
        } @empty {
          @if (page()) { <lf-empty icon="notifications_off" title="No notifications yet" message="We'll let you know when something changes." /> }
        }
        @if (page(); as p) {
          @if (p.totalPages > 1) {
            <div class="pager">
              <span>{{ p.totalElements }} notifications</span>
              <div class="pager-actions">
                <button class="btn sm icon-only" [disabled]="p.page === 0" (click)="load(p.page - 1)" aria-label="Previous"><span class="icon sm">chevron_left</span></button>
                <button class="btn sm icon-only" [disabled]="p.page + 1 >= p.totalPages" (click)="load(p.page + 1)" aria-label="Next"><span class="icon sm">chevron_right</span></button>
              </div>
            </div>
          }
        }
      </section>
    </div>
  `,
  styles: `
    .n-row { width: 100%; display: flex; gap: 14px; align-items: flex-start; text-align: left; padding: 16px 20px; border: 0; border-bottom: 1px solid var(--lf-border); background: transparent; cursor: pointer; transition: background var(--lf-dur-fast); font: inherit; color: inherit; }
    .n-row:hover { background: var(--lf-surface-2); }
    .n-row.unread { background: var(--lf-blue-50); }
    .d-block { display: block; margin-top: 2px; }
    .dot { width: 8px; height: 8px; border-radius: 50%; background: var(--lf-blue-600); margin-top: 8px; flex-shrink: 0; }
  `,
})
export class NotificationsComponent {
  protected readonly notifications = inject(NotificationService);
  private readonly router = inject(Router);
  private readonly auth = inject(AuthService);
  protected readonly page = signal<PageResponse<Notification> | null>(null);

  constructor() {
    this.load(0);
  }

  protected load(page: number): void {
    this.notifications.list(page, 20).subscribe((p) => this.page.set(p));
  }

  protected icon(n: Notification): string {
    const t = n.title.toLowerCase();
    if (t.includes('approved')) return 'task_alt';
    if (t.includes('disbursed')) return 'payments';
    if (t.includes('decision') || t.includes('reject')) return 'info';
    if (t.includes('sla')) return 'alarm';
    if (t.includes('information') || t.includes('info')) return 'help';
    if (t.includes('review')) return 'manage_search';
    return 'notifications';
  }

  protected open(n: Notification): void {
    if (!n.read) {
      this.notifications.markRead(n.id).subscribe();
      this.page.update((p) => (p ? { ...p, content: p.content.map((x) => (x.id === n.id ? { ...x, read: true } : x)) } : p));
    }
    if (n.applicationId) {
      void this.router.navigate([this.auth.hasRole('APPLICANT') ? '/applications' : '/review', n.applicationId]);
    }
  }

  protected markAll(): void {
    this.notifications.markAllRead().subscribe(() => this.load(this.page()?.page ?? 0));
  }
}
