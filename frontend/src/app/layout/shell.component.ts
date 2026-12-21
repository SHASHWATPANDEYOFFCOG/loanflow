import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatMenuModule } from '@angular/material/menu';
import { MatTooltipModule } from '@angular/material/tooltip';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter, interval, startWith, switchMap, catchError, of } from 'rxjs';
import { NotificationService } from '../core/api';
import { AuthService } from '../core/auth.service';
import { ROLE_LABEL } from '../core/format';
import { Notification, Role } from '../core/models';
import { RelTimePipe } from '../shared/pipes';

interface NavItem {
  label: string;
  icon: string;
  link: string;
  exact?: boolean;
}
interface NavSection {
  title: string;
  items: NavItem[];
}

const NAV: Record<Role, NavSection[]> = {
  APPLICANT: [
    {
      title: 'My loans',
      items: [
        { label: 'Overview', icon: 'space_dashboard', link: '/overview' },
        { label: 'Apply for a loan', icon: 'add_circle', link: '/apply', exact: true },
        { label: 'My applications', icon: 'folder_open', link: '/applications' },
      ],
    },
    {
      title: 'Insights',
      items: [
        { label: 'FairScore', icon: 'speed', link: '/fairscore' },
        { label: 'What-if simulator', icon: 'tune', link: '/what-if' },
      ],
    },
  ],
  LOAN_OFFICER: [
    {
      title: 'Work',
      items: [
        { label: 'Review queue', icon: 'inbox', link: '/review' },
        { label: 'SLA monitor', icon: 'timer', link: '/sla' },
      ],
    },
  ],
  MANAGER: [
    {
      title: 'Insights',
      items: [
        { label: 'Dashboard', icon: 'monitoring', link: '/manager' },
        { label: 'SLA monitor', icon: 'timer', link: '/sla' },
      ],
    },
    { title: 'Work', items: [{ label: 'Review queue', icon: 'inbox', link: '/review' }] },
  ],
  ADMIN: [
    {
      title: 'Administration',
      items: [
        { label: 'Loan products', icon: 'category', link: '/admin/products' },
        { label: 'Users & roles', icon: 'group', link: '/admin/users' },
        { label: 'Audit log', icon: 'policy', link: '/admin/audit' },
      ],
    },
    {
      title: 'Operations',
      items: [
        { label: 'Dashboard', icon: 'monitoring', link: '/manager' },
        { label: 'Review queue', icon: 'inbox', link: '/review' },
        { label: 'SLA monitor', icon: 'timer', link: '/sla' },
      ],
    },
  ],
};

@Component({
  selector: 'lf-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, MatMenuModule, MatTooltipModule, RelTimePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './shell.component.html',
  styleUrl: './shell.component.scss',
})
export class ShellComponent {
  protected readonly auth = inject(AuthService);
  protected readonly notifications = inject(NotificationService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly sidebarOpen = signal(false);
  protected readonly recent = signal<Notification[]>([]);
  protected readonly loadingNotifications = signal(false);

  protected readonly nav = computed(() => {
    const role = this.auth.role();
    return role ? NAV[role] : [];
  });
  protected readonly roleLabel = computed(() => {
    const role = this.auth.role();
    return role ? ROLE_LABEL[role] : '';
  });

  constructor() {
    // Poll the unread badge every 30 seconds.
    interval(30_000)
      .pipe(
        startWith(0),
        switchMap(() => this.notifications.refreshUnread().pipe(catchError(() => of(null)))),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe();

    this.router.events
      .pipe(
        filter((e) => e instanceof NavigationEnd),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe(() => this.sidebarOpen.set(false));
  }

  protected loadRecent(): void {
    this.loadingNotifications.set(true);
    this.notifications.list(0, 6).subscribe({
      next: (page) => {
        this.recent.set(page.content);
        this.loadingNotifications.set(false);
      },
      error: () => this.loadingNotifications.set(false),
    });
  }

  protected openNotification(n: Notification): void {
    if (!n.read) {
      this.notifications.markRead(n.id).subscribe();
      this.recent.update((list) => list.map((x) => (x.id === n.id ? { ...x, read: true } : x)));
    }
    if (n.applicationId) {
      const base = this.auth.hasRole('APPLICANT') ? '/applications' : '/review';
      void this.router.navigate([base, n.applicationId]);
    }
  }

  protected markAllRead(): void {
    this.notifications.markAllRead().subscribe(() => this.recent.update((list) => list.map((x) => ({ ...x, read: true }))));
  }

  protected logout(): void {
    this.auth.logout();
  }
}
