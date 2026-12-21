import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { ROLE_LABEL, STATUS_META } from '../core/format';
import { LoanStatus, Role, StatusHistory } from '../core/models';
import { LfDateTimePipe, RelTimePipe } from './pipes';

/** Vertical audit timeline of status changes, newest last. */
@Component({
  selector: 'lf-timeline',
  imports: [LfDateTimePipe, RelTimePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ol class="timeline stagger">
      @for (h of history(); track h.id; let last = $last) {
        <li [class.current]="last">
          <span class="dot" [class]="'dot ' + meta(h.toStatus).tone">
            <span class="icon sm filled">{{ meta(h.toStatus).icon }}</span>
          </span>
          <div class="body">
            <div class="row-between">
              <span class="title">{{ meta(h.toStatus).label }}</span>
              <time class="time" [attr.datetime]="h.changedAt" [attr.title]="h.changedAt | lfDateTime">
                {{ h.changedAt | relTime }}
              </time>
            </div>
            <div class="by">
              {{ h.changedByName ?? 'System' }}
              @if (h.changedByRole) {
                <span class="role">· {{ role(h.changedByRole) }}</span>
              }
            </div>
            @if (h.comment) {
              <blockquote>{{ h.comment }}</blockquote>
            }
          </div>
        </li>
      } @empty {
        <li class="empty-li subtle small">No activity yet.</li>
      }
    </ol>
  `,
  styles: `
    .timeline { list-style: none; margin: 0; padding: 0; position: relative; }
    li { position: relative; display: flex; gap: 14px; padding-bottom: 20px; }
    li:not(:last-child)::before { content: ''; position: absolute; left: 15px; top: 34px; bottom: 2px; width: 2px; background: var(--lf-border); }
    .dot { width: 32px; height: 32px; border-radius: 50%; display: grid; place-items: center; flex-shrink: 0; background: var(--lf-surface-3); color: var(--lf-text-2); border: 3px solid var(--lf-surface); box-shadow: 0 0 0 1px var(--lf-border); }
    .dot.blue { background: var(--lf-blue-50); color: var(--lf-blue-600); }
    .dot.violet { background: var(--lf-violet-100); color: var(--lf-violet-600); }
    .dot.amber { background: var(--lf-amber-50); color: var(--lf-amber-700); }
    .dot.cyan { background: var(--lf-cyan-100); color: var(--lf-cyan-600); }
    .dot.green { background: var(--lf-emerald-50); color: var(--lf-emerald-700); }
    .dot.red { background: var(--lf-red-50); color: var(--lf-red-700); }
    .dot.navy { background: var(--lf-navy-900); color: #fff; }
    .current .dot { box-shadow: 0 0 0 1px var(--lf-border), 0 0 0 6px rgba(47, 102, 243, 0.1); }
    .body { flex: 1; min-width: 0; padding-top: 4px; }
    .title { font-weight: 600; font-size: var(--lf-text-sm); }
    .time { font-size: var(--lf-text-xs); color: var(--lf-text-3); white-space: nowrap; }
    .by { font-size: var(--lf-text-xs); color: var(--lf-text-2); margin-top: 2px; }
    .role { color: var(--lf-text-3); }
    blockquote { margin: 8px 0 0; padding: 8px 12px; background: var(--lf-surface-2); border: 1px solid var(--lf-border); border-radius: 10px; font-size: var(--lf-text-sm); color: var(--lf-text); }
  `,
})
export class TimelineComponent {
  readonly history = input.required<StatusHistory[]>();
  protected meta(s: LoanStatus) {
    return STATUS_META[s];
  }
  protected role(r: Role) {
    return ROLE_LABEL[r];
  }
}
