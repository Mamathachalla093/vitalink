import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './core/auth.service';

@Component({
  selector: 'vl-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <header>
      <strong>VitalLink</strong><span class="muted">Care Console</span>
      <nav>
        <a routerLink="/" routerLinkActive="on" [routerLinkActiveOptions]="{ exact: true }">Worklist</a>
        <a routerLink="/copilot" routerLinkActive="on">Copilot</a>
      </nav>
      <span class="muted user">{{ auth.user() }} · demo-health</span>
    </header>
    <main><router-outlet /></main>
  `,
  styles: [`
    header { display: flex; gap: 12px; align-items: center; padding: 12px 24px; background: #fff; border-bottom: 1px solid var(--line); }
    nav { display: flex; gap: 16px; margin-left: 24px; }
    nav a { text-decoration: none; color: var(--muted); font-weight: 500; }
    nav a.on { color: var(--accent); }
    .user { margin-left: auto; font-size: 13px; }
    main { padding: 24px; max-width: 1280px; margin: 0 auto; }
  `],
})
export class AppComponent {
  readonly auth = inject(AuthService);
}
