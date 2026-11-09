import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { describeError } from '../../core/api/api-error';
import { AuthApi } from '../../core/api/auth-api';
import { saveFileNatively, shareFileNatively } from '../../core/native/native-files';
import { isNativeApp } from '../../core/platform';
import { Session } from '../../core/session';
import { ShellState } from '../../core/shell-state';
import { ToastService } from '../../core/toast-service';
import { Icon } from '../../shared/icon/icon';
import { TopBar } from '../../shared/top-bar/top-bar';

/**
 * The signed-in account: email confirmation, password, a copy of everything ("Export my data"), and
 * deleting the account with everything in it. Both stores require in-app account deletion.
 */
@Component({
  selector: 'app-account-page',
  imports: [FormsModule, Icon, RouterLink, TopBar],
  templateUrl: './account-page.html',
  styleUrl: './account-page.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AccountPage {
  protected readonly session = inject(Session);
  protected readonly shell = inject(ShellState);
  private readonly api = inject(AuthApi);
  private readonly toasts = inject(ToastService);
  protected readonly native = isNativeApp();

  protected readonly busy = signal('');
  protected readonly confirmingDelete = signal(false);
  protected readonly deleteError = signal('');
  protected password = '';

  protected async resendConfirmation(): Promise<void> {
    await this.run('Sending…', async () => {
      await firstValueFrom(this.api.resendVerification());
      this.toasts.show('Confirmation link sent. Check your inbox.', { icon: 'check' });
    });
  }

  protected async sendPasswordLink(): Promise<void> {
    const email = this.session.user()?.email;
    if (!email) return;
    await this.run('Sending…', async () => {
      await firstValueFrom(this.api.requestPasswordReset(email));
      this.toasts.show(`We sent a link to ${email} to choose a new password.`, { icon: 'check' });
    });
  }

  protected async exportData(): Promise<void> {
    await this.run('Preparing your export…', async () => {
      const blob = await firstValueFrom(this.api.exportData());
      const name = `inkfold-export-${new Date().toISOString().slice(0, 10)}.zip`;
      if (this.native) {
        const where = await saveFileNatively(blob, name);
        this.toasts.show(`Saved to ${where}.`, { icon: 'check' });
        await shareFileNatively(blob, name, 'Inkfold export');
      } else {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = name;
        link.click();
        setTimeout(() => URL.revokeObjectURL(url), 10_000);
      }
    });
  }

  protected async deleteAccount(): Promise<void> {
    if (!this.password) {
      this.deleteError.set('Enter your password to confirm.');
      return;
    }
    this.deleteError.set('');
    this.busy.set('Deleting…');
    try {
      await this.session.deleteAccount(this.password);
    } catch (error) {
      this.deleteError.set(describeError(error));
    } finally {
      this.password = '';
      this.busy.set('');
    }
  }

  protected cancelDelete(): void {
    this.confirmingDelete.set(false);
    this.password = '';
    this.deleteError.set('');
  }

  private async run(label: string, action: () => Promise<void>): Promise<void> {
    this.busy.set(label);
    try {
      await action();
    } catch (error) {
      this.toasts.show(describeError(error), { tone: 'alert' });
    } finally {
      this.busy.set('');
    }
  }
}
