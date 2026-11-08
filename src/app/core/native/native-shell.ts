import { inject, Injectable } from '@angular/core';
import { App } from '@capacitor/app';
import { SplashScreen } from '@capacitor/splash-screen';
import { StatusBar, Style } from '@capacitor/status-bar';
import { isNativeApp } from '../platform';
import { ShellState } from '../shell-state';

/**
 * Phone-app behaviour that a website doesn't need: status-bar colours that follow light and dark
 * mode, the Android back button, and hiding the splash screen once the first page is ready.
 */
@Injectable({ providedIn: 'root' })
export class NativeShell {
  private readonly shell = inject(ShellState);
  private started = false;

  async start(): Promise<void> {
    if (!isNativeApp() || this.started) return;
    this.started = true;

    const dark = matchMedia('(prefers-color-scheme: dark)');
    const applyTheme = () => void StatusBar.setStyle({ style: dark.matches ? Style.Dark : Style.Light }).catch(() => undefined);
    applyTheme();
    dark.addEventListener('change', applyTheme);

    // Back button: close the contacts drawer, let a page with unsaved work intervene, else go back
    // a page, else leave the app.
    await App.addListener('backButton', ({ canGoBack }) => {
      if (this.shell.navOpen()) this.shell.closeNav();
      else if (this.shell.backGuard?.()) return;
      else if (canGoBack) history.back();
      else void App.exitApp();
    });
  }

  /** Called once the first screen has rendered. */
  hideSplash(): void {
    if (isNativeApp()) void SplashScreen.hide({ fadeOutDuration: 200 });
  }
}
