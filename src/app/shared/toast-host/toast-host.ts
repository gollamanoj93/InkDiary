import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { ToastService } from '../../core/toast-service';
import { Icon } from '../icon/icon';

@Component({
  selector: 'app-toast-host',
  imports: [Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { role: 'status', 'aria-live': 'polite' },
  template: `
    @for (t of toasts.toasts(); track t.id) {
      <div class="toast" [class.alert]="t.tone === 'alert'">
        @if (t.icon) {
          <app-icon [name]="t.icon" />
        }
        <span class="body">
          @if (t.title) {
            <b>{{ t.title }}</b>
          }
          <span>{{ t.message }}</span>
        </span>
        <button type="button" class="close" aria-label="Dismiss" (click)="toasts.dismiss(t.id)"><app-icon name="x" /></button>
      </div>
    }
  `,
  styles: `
    :host {
      position: fixed;
      right: calc(16px + env(safe-area-inset-right, 0px));
      bottom: calc(16px + env(safe-area-inset-bottom, 0px));
      z-index: 60;
      display: flex;
      flex-direction: column;
      gap: 8px;
      max-width: min(380px, calc(100vw - 32px));
    }
    .toast {
      display: flex;
      gap: 10px;
      align-items: flex-start;
      padding: 12px 10px 12px 14px;
      border-radius: 10px;
      background: var(--ink);
      color: var(--paper);
      box-shadow: var(--shadow);
      font-size: 14px;
      animation: toast-in 0.2s ease-out;
    }
    .toast.alert { background: var(--rose); color: var(--on-rose); }
    .body { display: flex; flex-direction: column; flex: 1; min-width: 0; }
    .close { border: 0; background: none; color: inherit; opacity: 0.7; padding: 2px; }
    .close:hover { opacity: 1; }
    @keyframes toast-in { from { transform: translateY(8px); opacity: 0; } }
    @media (prefers-reduced-motion: reduce) { .toast { animation: none; } }
  `,
})
export class ToastHost {
  protected readonly toasts = inject(ToastService);
}
