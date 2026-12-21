import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { LoanService } from '../../core/api';
import { FairScore, LoanSummary } from '../../core/models';
import { InrPipe } from '../../shared/pipes';
import { EmptyStateComponent } from '../../shared/ui';
import { FairScorePanelComponent } from '../loan/fairscore-panel.component';
import { PathToYesComponent } from '../loan/path-to-yes.component';

@Component({
  selector: 'lf-fairscore-center',
  imports: [RouterLink, InrPipe, FairScorePanelComponent, PathToYesComponent, EmptyStateComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page">
      <header class="page-header">
        <div>
          <div class="eyebrow">FairScore center</div>
          <h1>Your FairScore, explained</h1>
          <p>A 300–900 score built from six months of real cash flow. Every point is traceable to something in your statement.</p>
        </div>
        @if (scored().length > 1) {
          <div class="actions">
            <select class="select" style="min-width:260px" [value]="selectedId()" (change)="select(+$any($event.target).value)" aria-label="Application">
              @for (a of scored(); track a.id) {
                <option [value]="a.id">{{ a.applicationNumber }} · {{ a.productName }} · {{ a.amount | inr }}</option>
              }
            </select>
          </div>
        }
      </header>

      @if (loading()) {
        <div class="grid grid-side-main"><div class="skeleton" style="height:420px"></div><div class="skeleton" style="height:420px"></div></div>
      } @else if (score(); as fs) {
        <lf-fairscore-panel [score]="fs" />

        @if (selectedId(); as id) {
          <section class="card mt-6">
            <div class="card-header">
              <div>
                <h2><span class="icon" style="color:var(--lf-emerald-600)">route</span> Path to Yes</h2>
                <div class="card-sub">Concrete changes that would make {{ selected()?.applicationNumber }} affordable</div>
              </div>
              <a class="btn ghost sm" [routerLink]="['/applications', id]">Open application <span class="icon sm">arrow_forward</span></a>
            </div>
            <div class="card-body">
              <lf-path-to-yes [applicationId]="id" [productId]="productId()" />
            </div>
          </section>
        }
      } @else {
        <div class="card">
          <lf-empty icon="speed" title="No FairScore yet"
                    message="Start an application and link your bank account (or upload a CSV statement). Your score appears in seconds.">
            <a class="btn primary" routerLink="/apply">Start an application</a>
          </lf-empty>
        </div>
      }
    </div>
  `,
})
export class FairScoreCenterComponent {
  private readonly loans = inject(LoanService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  protected readonly loading = signal(true);
  protected readonly scored = signal<LoanSummary[]>([]);
  protected readonly selectedId = signal<number | null>(null);
  protected readonly selected = signal<LoanSummary | null>(null);
  protected readonly productId = signal<number | null>(null);
  protected readonly score = signal<FairScore | null>(null);

  constructor() {
    this.loans.mine({ size: 50, sort: 'createdAt,desc' }).subscribe({
      next: (page) => {
        const scored = page.content.filter((a) => a.fairScore !== null);
        this.scored.set(scored);
        const requested = Number(this.route.snapshot.queryParamMap.get('app'));
        const initial = scored.find((a) => a.id === requested) ?? scored[0];
        if (initial) this.select(initial.id);
        else this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  protected select(id: number): void {
    this.selectedId.set(id);
    this.selected.set(this.scored().find((a) => a.id === id) ?? null);
    this.loading.set(true);
    void this.router.navigate([], { queryParams: { app: id }, replaceUrl: true });
    this.loans.get(id).subscribe({
      next: (d) => {
        this.score.set(d.fairScore);
        this.productId.set(d.product.id);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }
}
