import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { AdminApi, LoanService } from '../../core/api';
import { apiMessage } from '../../core/interceptors';
import { LoanProduct, LoanProductRequest } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { InrPipe } from '../../shared/pipes';

@Component({
  selector: 'lf-products',
  imports: [ReactiveFormsModule, InrPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page">
      <header class="page-header">
        <div>
          <div class="eyebrow">Administration</div>
          <h1>Loan products</h1>
          <p>Rates and limits applicants see in the wizard. Deactivating a product hides it from new applications; existing ones are unaffected.</p>
        </div>
        <div class="actions"><button class="btn primary" (click)="startCreate()"><span class="icon sm">add</span> New product</button></div>
      </header>

      <div class="grid" [class.grid-main-side]="editing() !== null">
        <section class="card">
          <div class="table-wrap">
            <table class="table">
              <thead><tr><th>Product</th><th class="right">Rate</th><th>Amount range</th><th>Tenure</th><th>Status</th><th></th></tr></thead>
              <tbody>
                @for (p of products(); track p.id) {
                  <tr [class.selected-row]="editing()?.id === p.id">
                    <td><div class="cell-title">{{ p.name }}</div><div class="cell-sub truncate" style="max-width:280px">{{ p.description }}</div></td>
                    <td class="right tnum strong">{{ p.interestRate }}%</td>
                    <td class="tnum small">{{ p.minAmount | inr }} – {{ p.maxAmount | inr }}</td>
                    <td class="tnum small">{{ p.minTenureMonths }}–{{ p.maxTenureMonths }} mo</td>
                    <td><span class="badge" [class.green]="p.active">{{ p.active ? 'Active' : 'Inactive' }}</span></td>
                    <td class="right nowrap">
                      <button class="btn ghost sm" (click)="startEdit(p)"><span class="icon sm">edit</span> Edit</button>
                      @if (p.active) {
                        <button class="btn ghost sm" (click)="deactivate(p)" [attr.aria-label]="'Deactivate ' + p.name"><span class="icon sm">block</span></button>
                      }
                    </td>
                  </tr>
                } @empty {
                  <tr><td colspan="6"><div class="skeleton line"></div><div class="skeleton line"></div></td></tr>
                }
              </tbody>
            </table>
          </div>
        </section>

        @if (editing() !== null) {
          <section class="card sticky-side animate-in">
            <div class="card-header">
              <h3>{{ editing()?.id ? 'Edit ' + editing()?.name : 'New product' }}</h3>
              <button class="btn ghost icon-only sm" (click)="editing.set(null)" aria-label="Close"><span class="icon sm">close</span></button>
            </div>
            <form class="card-body stack-sm" [formGroup]="form" (ngSubmit)="save()" novalidate>
              <div class="field"><label for="pn">Name</label><input id="pn" class="input" formControlName="name" /></div>
              <div class="field"><label for="pd">Description</label><textarea id="pd" class="textarea" rows="2" formControlName="description"></textarea></div>
              <div class="field"><label for="pr">Interest rate (% p.a.)</label><input id="pr" class="input" type="number" step="0.05" formControlName="interestRate" /></div>
              <div class="form-grid">
                <div class="field"><label for="pmin">Min amount</label><input id="pmin" class="input" type="number" formControlName="minAmount" /></div>
                <div class="field"><label for="pmax">Max amount</label><input id="pmax" class="input" type="number" formControlName="maxAmount" /></div>
                <div class="field"><label for="tmin">Min tenure (mo)</label><input id="tmin" class="input" type="number" formControlName="minTenureMonths" /></div>
                <div class="field"><label for="tmax">Max tenure (mo)</label><input id="tmax" class="input" type="number" formControlName="maxTenureMonths" /></div>
              </div>
              <label class="check"><input type="checkbox" formControlName="active" /><span>Active (offered to applicants)</span></label>
              @if (error()) { <div class="alert danger"><span class="icon filled">error</span><div>{{ error() }}</div></div> }
              <div class="row mt-2">
                <button type="button" class="btn ghost" (click)="editing.set(null)">Cancel</button>
                <button type="submit" class="btn primary grow" [disabled]="saving()">@if (saving()) { <span class="spinner"></span> } Save product</button>
              </div>
            </form>
          </section>
        }
      </div>
    </div>
  `,
  styles: `tr.selected-row { background: var(--lf-blue-50); }`,
})
export class ProductsComponent {
  private readonly api = inject(AdminApi);
  private readonly loans = inject(LoanService);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(NonNullableFormBuilder);

  protected readonly products = signal<LoanProduct[]>([]);
  protected readonly editing = signal<Partial<LoanProduct> | null>(null);
  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly form = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(60)]],
    description: ['', Validators.maxLength(500)],
    interestRate: [10, [Validators.required, Validators.min(0), Validators.max(40)]],
    minAmount: [50000, [Validators.required, Validators.min(1000)]],
    maxAmount: [500000, [Validators.required, Validators.min(1000)]],
    minTenureMonths: [12, [Validators.required, Validators.min(1), Validators.max(480)]],
    maxTenureMonths: [60, [Validators.required, Validators.min(1), Validators.max(480)]],
    active: [true],
  });

  constructor() {
    this.load();
  }

  private load(): void {
    this.api.products().subscribe((p) => this.products.set(p));
  }

  protected startCreate(): void {
    this.error.set(null);
    this.form.reset();
    this.editing.set({});
  }

  protected startEdit(p: LoanProduct): void {
    this.error.set(null);
    this.form.setValue({
      name: p.name,
      description: p.description ?? '',
      interestRate: p.interestRate,
      minAmount: p.minAmount,
      maxAmount: p.maxAmount,
      minTenureMonths: p.minTenureMonths,
      maxTenureMonths: p.maxTenureMonths,
      active: p.active,
    });
    this.editing.set(p);
  }

  protected save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.error.set('Check the highlighted fields.');
      return;
    }
    const v = this.form.getRawValue();
    if (v.maxAmount < v.minAmount || v.maxTenureMonths < v.minTenureMonths) {
      this.error.set('Maximums must be greater than or equal to minimums.');
      return;
    }
    const body: LoanProductRequest = { ...v, description: v.description || null };
    const id = this.editing()?.id;
    this.saving.set(true);
    (id ? this.api.updateProduct(id, body) : this.api.createProduct(body)).subscribe({
      next: (p) => {
        this.saving.set(false);
        this.editing.set(null);
        this.loans.invalidateProducts();
        this.toast.success(`${p.name} saved`);
        this.load();
      },
      error: (err: unknown) => {
        this.saving.set(false);
        this.error.set(apiMessage(err, 'Could not save the product'));
      },
    });
  }

  protected deactivate(p: LoanProduct): void {
    if (!confirm(`Deactivate ${p.name}? It will no longer be offered to new applicants.`)) return;
    this.api.deactivateProduct(p.id).subscribe(() => {
      this.loans.invalidateProducts();
      this.toast.success(`${p.name} deactivated`);
      this.load();
    });
  }
}
