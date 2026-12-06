import { Injectable, signal } from '@angular/core';

/**
 * Local dev auth: mints a token from the platform's /dev/token endpoint.
 * In production replace with an OIDC client (e.g. angular-oauth2-oidc against Keycloak);
 * the rest of the app only depends on token().
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  readonly token = signal<string | null>(null);
  readonly user = signal('nurse.jane');

  async login(): Promise<void> {
    const res = await fetch(`/dev/token?user=${this.user()}&tenant=demo-health`, { method: 'POST' });
    const body = await res.json();
    this.token.set(body.access_token);
  }
}
