import { Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { NativeShell } from './core/native/native-shell';
import { Session } from './core/session';
import { ShellState } from './core/shell-state';
import { Sidebar } from './layout/sidebar/sidebar';
import { ToastHost } from './shared/toast-host/toast-host';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, Sidebar, ToastHost],
  templateUrl: './app.html',
  styleUrl: './app.css',
  host: {
    '[class.bare]': 'shell.onSignInPage()',
    '(document:keydown.escape)': 'shell.closeNav()',
  },
})
export class App {
  protected readonly shell = inject(ShellState);

  constructor() {
    // Phone apps: native status bar and back button, and the splash screen until the diary is loaded.
    const native = inject(NativeShell);
    void native.start();
    void inject(Session).ensureStarted().finally(() => setTimeout(() => native.hideSplash(), 150));
  }
}
