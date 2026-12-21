import { ComponentFixture, TestBed } from '@angular/core/testing';
import { EmiPreviewComponent } from './emi-preview.component';
import { calculateEmi } from '../core/format';

describe('EmiPreviewComponent', () => {
  let fixture: ComponentFixture<EmiPreviewComponent>;
  let component: EmiPreviewComponent;

  function setInputs(amount: number, rate: number, tenure: number, income: number | null = null): void {
    fixture.componentRef.setInput('amount', amount);
    fixture.componentRef.setInput('rate', rate);
    fixture.componentRef.setInput('tenure', tenure);
    fixture.componentRef.setInput('income', income);
    fixture.detectChanges();
  }

  function text(testId: string): string {
    return (fixture.nativeElement as HTMLElement).querySelector(`[data-testid="${testId}"]`)?.textContent?.trim() ?? '';
  }

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [EmiPreviewComponent] });
    fixture = TestBed.createComponent(EmiPreviewComponent);
    component = fixture.componentInstance;
  });

  it('matches the server EMI calculator for known values', () => {
    // Same reference values as the backend EmiCalculatorTest
    expect(calculateEmi(100000, 10, 12)).toBe(8791.59);
    expect(calculateEmi(500000, 8.5, 240)).toBe(4339.12);
    expect(calculateEmi(300000, 12.5, 36)).toBe(10036.09);
    expect(calculateEmi(250000, 9.25, 60)).toBe(5219.97);
  });

  it('handles a zero interest rate and invalid input', () => {
    expect(calculateEmi(120000, 0, 12)).toBe(10000);
    expect(calculateEmi(0, 10, 12)).toBe(0);
    expect(calculateEmi(100000, 10, 0)).toBe(0);
  });

  it('renders EMI and total interest with Indian rupee formatting', () => {
    setInputs(100000, 10, 12);
    expect(text('emi-value')).toBe('₹8,792');
    expect(component.totalInterest()).toBeCloseTo(5499.08, 2);
    expect(text('emi-interest')).toBe('₹5,499');
  });

  it('updates instantly when inputs change', () => {
    setInputs(100000, 10, 12);
    const before = component.emi();
    setInputs(100000, 10, 24);
    expect(component.emi()).toBeLessThan(before);
    expect(text('emi-value')).toBe('₹4,614');
  });

  it('hides the affordability line when income is unknown', () => {
    setInputs(300000, 12.5, 36, null);
    expect(text('emi-ratio')).toBe('');
  });

  it('flags EMIs above 50% of income', () => {
    setInputs(300000, 12.5, 36, 15000);
    expect(component.eligible()).toBeFalse();
    expect(text('emi-ratio')).toContain('67%');
    expect(text('emi-ratio')).toContain('above the 50% limit');
  });

  it('accepts EMIs within 50% of income', () => {
    setInputs(300000, 12.5, 36, 65000);
    expect(component.eligible()).toBeTrue();
    expect(text('emi-ratio')).toContain('within the 50% limit');
  });
});
