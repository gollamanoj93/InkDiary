import { Injectable, signal } from '@angular/core';
import type { IconName } from '../shared/icon/icon';

export interface Toast {
  id: number;
  message: string;
  title?: string;
  tone: 'info' | 'alert';
  icon?: IconName;
}

@Injectable({ providedIn: 'root' })
export class ToastService {
  private nextId = 0;
  readonly toasts = signal<Toast[]>([]);

  show(message: string, options: Omit<Toast, 'id' | 'message' | 'tone'> & { tone?: Toast['tone'] } = {}): void {
    const toast: Toast = { id: ++this.nextId, message, tone: options.tone ?? 'info', title: options.title, icon: options.icon };
    this.toasts.update((list) => [...list, toast]);
    setTimeout(() => this.dismiss(toast.id), toast.tone === 'alert' ? 9000 : 3200);
  }

  dismiss(id: number): void {
    this.toasts.update((list) => list.filter((t) => t.id !== id));
  }
}
