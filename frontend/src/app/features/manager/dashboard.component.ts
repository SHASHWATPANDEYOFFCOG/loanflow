import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { ChartConfiguration } from 'chart.js';
import { BaseChartDirective, provideCharts, withDefaultRegisterables } from 'ng2-charts';
import { OpsService } from '../../core/api';
import { STATUS_META, formatHours, formatInrCompact } from '../../core/format';
import { DashboardStats, LoanStatus } from '../../core/models';
import { HoursPipe, InrCompactPipe, LfDateTimePipe } from '../../shared/pipes';

const FONT = { family: 'Inter, system-ui, sans-serif', size: 12 };
const GRID = '#EEF2F7';
const TEXT = '#7A8699';
const C = {
  blue: '#1E4FD8',
  blueSoft: '#A9BCEB',
  green: '#10B981',
  red: '#EF4444',
  amber: '#F59E0B',
  violet: '#7C3AED',
  cyan: '#0891B2',
  navy: '#0B1F3A',
  gray: '#CDD5E0',
};
const STATUS_COLOR: Record<LoanStatus, string> = {
  DRAFT: C.gray,
  SUBMITTED: C.blue,
  UNDER_REVIEW: C.violet,
  MORE_INFO_REQUIRED: C.amber,
  OFFICER_APPROVED: C.cyan,
  MANAGER_APPROVED: C.green,
  DISBURSED: C.navy,
  REJECTED: C.red,
};

@Component({
  selector: 'lf-dashboard',
  imports: [BaseChartDirective, RouterLink, DecimalPipe, InrCompactPipe, HoursPipe, LfDateTimePipe],
  providers: [provideCharts(withDefaultRegisterables())],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './dashboard.component.html',
  styles: `
    .kpis { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 16px; }
    .kpi { padding: 20px; position: relative; overflow: hidden; }
    .kpi .stat-value { font-size: var(--lf-text-3xl); }
    .kpi.hero-kpi { color: #fff; border: 0; background: linear-gradient(135deg, var(--lf-navy-900), var(--lf-blue-600)); }
    .kpi.hero-kpi .stat-label, .kpi.hero-kpi .stat-foot { color: rgba(255,255,255,.75); }
    .kpi.alert-kpi { border-color: var(--lf-red-100); background: linear-gradient(180deg, var(--lf-red-50), var(--lf-surface)); }
    .chart-box { position: relative; height: 280px; }
    .chart-box.sm { height: 240px; }
    .charts { display: grid; grid-template-columns: minmax(0, 1.6fr) minmax(0, 1fr); gap: 20px; }
    .workload td .bar { height: 6px; border-radius: 999px; background: var(--lf-surface-3); overflow: hidden; min-width: 80px; }
    .workload td .bar span { display: block; height: 100%; background: var(--lf-blue-600); border-radius: inherit; }
    @media (max-width: 1200px) { .kpis { grid-template-columns: repeat(2, minmax(0, 1fr)); } .charts { grid-template-columns: minmax(0, 1fr); } }
    @media (max-width: 560px) { .kpis { grid-template-columns: minmax(0, 1fr); } }
  `,
})
export class DashboardComponent {
  private readonly ops = inject(OpsService);
  protected readonly stats = signal<DashboardStats | null>(null);
  protected readonly loading = signal(true);
  protected readonly error = signal(false);

  protected readonly monthly = computed<ChartConfiguration<'bar'>['data'] | null>(() => {
    const s = this.stats();
    if (!s) return null;
    const labels = s.applicationsPerMonth.map((m) => monthLabel(m.month));
    return {
      labels,
      datasets: [
        { label: 'Submitted', data: s.applicationsPerMonth.map((m) => m.submitted), backgroundColor: C.blueSoft, borderRadius: 6, maxBarThickness: 26 },
        { label: 'Approved', data: s.applicationsPerMonth.map((m) => m.approved), backgroundColor: C.green, borderRadius: 6, maxBarThickness: 26 },
        { label: 'Rejected', data: s.applicationsPerMonth.map((m) => m.rejected), backgroundColor: C.red, borderRadius: 6, maxBarThickness: 26 },
      ],
    };
  });

  protected readonly byProduct = computed<ChartConfiguration<'doughnut'>['data'] | null>(() => {
    const s = this.stats();
    if (!s) return null;
    return {
      labels: s.amountByProduct.map((p) => p.product),
      datasets: [
        {
          data: s.amountByProduct.map((p) => p.amount),
          backgroundColor: [C.blue, C.green, C.amber, C.violet, C.cyan, C.navy],
          borderWidth: 3,
          borderColor: '#fff',
          hoverOffset: 6,
        },
      ],
    };
  });

  protected readonly statusMix = computed<ChartConfiguration<'bar'>['data'] | null>(() => {
    const s = this.stats();
    if (!s) return null;
    const entries = (Object.keys(STATUS_META) as LoanStatus[]).filter((k) => (s.countsByStatus[k] ?? 0) > 0);
    return {
      labels: entries.map((k) => STATUS_META[k].label),
      datasets: [{ label: 'Applications', data: entries.map((k) => s.countsByStatus[k] ?? 0), backgroundColor: entries.map((k) => STATUS_COLOR[k]), borderRadius: 6, maxBarThickness: 18 }],
    };
  });

  protected readonly stageTimes = computed<ChartConfiguration<'bar'>['data'] | null>(() => {
    const s = this.stats();
    if (!s) return null;
    const rows = s.avgTimePerStage.filter((r) => r.status !== 'DRAFT');
    return {
      labels: rows.map((r) => STATUS_META[r.status]?.label ?? r.status),
      datasets: [
        {
          label: 'Avg hours',
          data: rows.map((r) => Math.round(r.avgHours * 10) / 10),
          backgroundColor: rows.map((r) => (r.slaHours && r.avgHours > r.slaHours ? C.red : C.blue)),
          borderRadius: 6,
          maxBarThickness: 30,
        },
        {
          label: 'SLA hours',
          data: rows.map((r) => r.slaHours ?? null) as number[],
          backgroundColor: 'rgba(11,31,58,0.12)',
          borderRadius: 6,
          maxBarThickness: 30,
        },
      ],
    };
  });

  protected readonly maxWorkload = computed(() => Math.max(1, ...(this.stats()?.officerWorkload ?? []).map((o) => o.active)));

  protected readonly barOptions: ChartConfiguration<'bar'>['options'] = {
    responsive: true,
    maintainAspectRatio: false,
    animation: { duration: matchMedia('(prefers-reduced-motion: reduce)').matches ? 0 : 700 },
    plugins: {
      legend: { position: 'bottom', labels: { usePointStyle: true, pointStyle: 'rectRounded', font: FONT, color: TEXT, padding: 16 } },
      tooltip: tooltip(),
    },
    scales: {
      x: { grid: { display: false }, ticks: { font: FONT, color: TEXT } },
      y: { beginAtZero: true, grid: { color: GRID }, border: { display: false }, ticks: { font: FONT, color: TEXT, precision: 0 } },
    },
  };

  protected readonly hBarOptions: ChartConfiguration<'bar'>['options'] = {
    indexAxis: 'y',
    responsive: true,
    maintainAspectRatio: false,
    animation: { duration: matchMedia('(prefers-reduced-motion: reduce)').matches ? 0 : 700 },
    plugins: { legend: { display: false }, tooltip: tooltip() },
    scales: {
      x: { beginAtZero: true, grid: { color: GRID }, border: { display: false }, ticks: { font: FONT, color: TEXT, precision: 0 } },
      y: { grid: { display: false }, ticks: { font: FONT, color: TEXT } },
    },
  };

  protected readonly stageOptions: ChartConfiguration<'bar'>['options'] = {
    ...this.barOptions,
    plugins: {
      legend: { position: 'bottom', labels: { usePointStyle: true, font: FONT, color: TEXT, padding: 16 } },
      tooltip: { ...tooltip(), callbacks: { label: (ctx) => `${ctx.dataset.label}: ${formatHours(Number(ctx.raw))}` } },
    },
  };

  protected readonly doughnutOptions: ChartConfiguration<'doughnut'>['options'] = {
    responsive: true,
    maintainAspectRatio: false,
    cutout: '68%',
    animation: { duration: matchMedia('(prefers-reduced-motion: reduce)').matches ? 0 : 900 },
    plugins: {
      legend: { position: 'bottom', labels: { usePointStyle: true, font: FONT, color: TEXT, padding: 14 } },
      tooltip: { ...tooltip(), callbacks: { label: (ctx) => `${ctx.label}: ${formatInrCompact(Number(ctx.raw))}` } },
    },
  };

  constructor() {
    this.load();
  }

  protected load(): void {
    this.loading.set(true);
    this.error.set(false);
    this.ops.dashboard().subscribe({
      next: (s) => {
        this.stats.set(s);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.error.set(true);
      },
    });
  }
}

function monthLabel(m: string): string {
  const [y, mo] = m.split('-').map(Number);
  return new Date(y!, (mo ?? 1) - 1, 1).toLocaleString('en-IN', { month: 'short', year: '2-digit' });
}

function tooltip() {
  return {
    backgroundColor: '#0B1F3A',
    titleFont: { ...FONT, weight: 'bold' as const },
    bodyFont: FONT,
    padding: 10,
    cornerRadius: 8,
    boxPadding: 4,
  };
}
