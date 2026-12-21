import { Pipe, PipeTransform } from '@angular/core';
import {
  formatDate,
  formatDateTime,
  formatHours,
  formatInr,
  formatInrCompact,
  formatPct,
  formatTenure,
  humanize,
  relativeTime,
} from '../core/format';

@Pipe({ name: 'inr' })
export class InrPipe implements PipeTransform {
  transform(value: number | null | undefined, decimals = false): string {
    return formatInr(value, decimals);
  }
}

@Pipe({ name: 'inrCompact' })
export class InrCompactPipe implements PipeTransform {
  transform(value: number | null | undefined): string {
    return formatInrCompact(value);
  }
}

@Pipe({ name: 'pct' })
export class PctPipe implements PipeTransform {
  transform(value: number | null | undefined, digits = 0): string {
    return formatPct(value, digits);
  }
}

@Pipe({ name: 'hours' })
export class HoursPipe implements PipeTransform {
  transform(value: number | null | undefined): string {
    return formatHours(value);
  }
}

@Pipe({ name: 'tenure' })
export class TenurePipe implements PipeTransform {
  transform(value: number): string {
    return formatTenure(value);
  }
}

@Pipe({ name: 'lfDate' })
export class LfDatePipe implements PipeTransform {
  transform(value: string | null | undefined): string {
    return formatDate(value);
  }
}

@Pipe({ name: 'lfDateTime' })
export class LfDateTimePipe implements PipeTransform {
  transform(value: string | null | undefined): string {
    return formatDateTime(value);
  }
}

@Pipe({ name: 'relTime' })
export class RelTimePipe implements PipeTransform {
  transform(value: string | null | undefined): string {
    return relativeTime(value);
  }
}

@Pipe({ name: 'humanize' })
export class HumanizePipe implements PipeTransform {
  transform(value: string | null | undefined): string {
    return humanize(value);
  }
}

export const LF_PIPES = [
  InrPipe,
  InrCompactPipe,
  PctPipe,
  HoursPipe,
  TenurePipe,
  LfDatePipe,
  LfDateTimePipe,
  RelTimePipe,
  HumanizePipe,
] as const;
