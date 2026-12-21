import { Injectable, inject } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';

@Injectable({ providedIn: 'root' })
export class ToastService {
  private readonly snack = inject(MatSnackBar);

  success(message: string): void {
    this.open(message, 'lf-toast-success', 3500);
  }

  error(message: string): void {
    this.open(message, 'lf-toast-error', 6000);
  }

  info(message: string): void {
    this.open(message, 'lf-toast-info', 4000);
  }

  private open(message: string, panelClass: string, duration: number): void {
    this.snack.open(message, 'Dismiss', {
      duration,
      panelClass,
      horizontalPosition: 'right',
      verticalPosition: 'bottom',
    });
  }
}
