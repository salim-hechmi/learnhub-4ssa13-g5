import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { DEMO_ACCOUNTS, IdentityService, errorMessage } from '../../core/identity';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
  <section class="mk-panel lh-login">
    <div class="lh-login-head">
      <span class="lh-logo">L</span>
      <div>
        <h1>Connexion LearnHub</h1>
        <p class="mk-muted">Authentification Keycloak · realm <code>learnhub</code> · client <code>learnhub-front</code></p>
      </div>
    </div>

    @if (expired) { <p class="lh-login-warn">Session expirée ou jeton refusé par la Gateway : reconnectez-vous.</p> }

    <form (ngSubmit)="submit()" class="lh-login-form">
      <label class="mk-field"><span>Nom d'utilisateur</span>
        <input class="mk-input" name="username" [(ngModel)]="username" autocomplete="username" required></label>
      <label class="mk-field"><span>Mot de passe</span>
        <input class="mk-input" name="password" type="password" [(ngModel)]="password" autocomplete="current-password" required></label>
      <button class="mk-btn primary" type="submit" [disabled]="busy()">{{ busy() ? 'Connexion…' : 'Se connecter' }}</button>
      @if (error()) { <p class="lh-login-error">{{ error() }}</p> }
    </form>

    <h3>Comptes de démonstration <small class="mk-muted">(mot de passe = nom d'utilisateur)</small></h3>
    <div class="lh-demo">
      @for (a of accounts; track a.username) {
        <button class="mk-btn ghost" type="button" (click)="quick(a.username)" [disabled]="busy()">
          <b>{{ a.username }}</b><span class="mk-muted">{{ a.label }} · {{ a.role }}</span>
        </button>
      }
    </div>
  </section>`
})
export class LoginComponent {
  private readonly identity = inject(IdentityService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  readonly accounts = DEMO_ACCOUNTS;
  readonly busy = signal(false);
  readonly error = signal('');
  readonly expired = this.route.snapshot.queryParamMap.has('expired');
  username = '';
  password = '';

  quick(username: string): void {
    this.username = username;
    this.password = username;
    this.submit();
  }

  async submit(): Promise<void> {
    if (!this.username || !this.password) return;
    this.busy.set(true);
    this.error.set('');
    try {
      await this.identity.login(this.username.trim(), this.password);
      const redirect = this.route.snapshot.queryParamMap.get('redirect');
      await this.router.navigateByUrl(redirect && !redirect.startsWith('/login') ? redirect : '/');
    } catch (e) {
      const status = (e as { status?: number }).status;
      this.error.set(status === 401 ? 'Identifiants refusés par Keycloak' : status === 0 ? 'Keycloak injoignable' : errorMessage(e));
    } finally {
      this.busy.set(false);
    }
  }
}
