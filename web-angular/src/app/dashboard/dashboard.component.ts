import { Component, computed, DestroyRef, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe, PercentPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { Apollo } from 'apollo-angular';
import { map } from 'rxjs';
import { ACK_ALERT, Alert, ALERT_RAISED, PatientRow, WORKLIST } from '../core/operations';

/** Care-team worklist: patients ranked by deterioration risk, with a live alert feed (GraphQL subscription). */
@Component({
  selector: 'vl-dashboard',
  imports: [RouterLink, DatePipe, DecimalPipe, PercentPipe],
  template: `
    <section class="grid">
      <div class="panel">
        <div class="head">
          <h2>Worklist</h2>
          <select (change)="program.set($any($event.target).value || null); refetch()">
            <option value="">All programmes</option>
            @for (p of programs; track p) { <option [value]="p">{{ p }}</option> }
          </select>
        </div>
        <table>
          <thead><tr><th>Patient</th><th>Programme</th><th>Risk</th><th>Latest vitals</th><th>Open alerts</th></tr></thead>
          <tbody>
            @for (p of ranked(); track p.id) {
              <tr>
                <td><a [routerLink]="['/patients', p.id]">{{ p.displayName }}</a><div class="muted small">{{ p.mrn }}</div></td>
                <td>{{ p.careProgram }}</td>
                <td><div class="risk"><span [style.width.%]="p.riskScore * 100" [class.high]="p.riskScore >= 0.5"></span></div>{{ p.riskScore | percent:'1.0-0' }}</td>
                <td class="small">
                  @for (v of p.latestVitals; track v.id) { <span class="vital">{{ v.vitalSign }} {{ v.value | number:'1.0-1' }}{{ v.unit }}</span> }
                </td>
                <td>@for (a of p.openAlerts; track a.id) { <span class="pill" [class]="a.severity">{{ a.ruleCode }}</span> }</td>
              </tr>
            } @empty {
              <tr><td colspan="5" class="muted">No enrolled patients yet — run scripts/demo-seed.sh</td></tr>
            }
          </tbody>
        </table>
      </div>

      <aside class="panel">
        <h2>Live alerts <span class="dot" [class.on]="live()"></span></h2>
        @for (a of feed(); track a.id) {
          <article [class]="a.severity">
            <div><span class="pill" [class]="a.severity">{{ a.severity }}</span> <strong>{{ a.ruleCode }}</strong></div>
            <p>{{ a.message }}</p>
            <div class="row">
              <span class="muted small">{{ a.raisedAt | date:'shortTime' }}</span>
              <a [routerLink]="['/patients', a.patientId]">Open patient</a>
              @if (a.status === 'OPEN') { <button (click)="ack(a)">Acknowledge</button> }
              @else { <span class="muted small">Ack'd by {{ a.acknowledgedBy }}</span> }
            </div>
          </article>
        } @empty { <p class="muted">Waiting for alerts…</p> }
      </aside>
    </section>
  `,
  styles: [`
    .grid { display: grid; grid-template-columns: 1fr 360px; gap: 16px; }
    .head { display: flex; justify-content: space-between; align-items: center; }
    h2 { margin: 0 0 12px; font-size: 18px; }
    .small { font-size: 12px; }
    .vital { display: inline-block; margin-right: 8px; }
    .risk { width: 60px; height: 6px; background: var(--line); border-radius: 3px; display: inline-block; margin-right: 6px; }
    .risk span { display: block; height: 100%; background: var(--ok); border-radius: 3px; }
    .risk span.high { background: var(--crit); }
    article { border-left: 3px solid var(--line); padding: 8px 12px; margin-bottom: 10px; }
    article.CRITICAL { border-color: var(--crit); } article.WARNING { border-color: var(--warn); }
    article p { margin: 6px 0; font-size: 14px; }
    .row { display: flex; gap: 12px; align-items: center; }
    .dot { display: inline-block; width: 8px; height: 8px; border-radius: 50%; background: var(--line); }
    .dot.on { background: var(--ok); }
  `],
})
export class DashboardComponent {
  private readonly apollo = inject(Apollo);
  readonly programs = ['HEART_FAILURE', 'HYPERTENSION', 'COPD', 'DIABETES', 'POST_SURGICAL'];
  readonly program = signal<string | null>(null);
  readonly live = signal(false);
  readonly feed = signal<Alert[]>([]);

  private readonly worklist = this.apollo.watchQuery<{ patients: { items: PatientRow[] } }>({
    query: WORKLIST, variables: { program: null }, pollInterval: 30_000,
  });
  private readonly patients = toSignal(this.worklist.valueChanges.pipe(map(r => r.data?.patients.items ?? [])), { initialValue: [] });
  readonly ranked = computed(() => [...this.patients()].sort((a, b) => b.riskScore - a.riskScore));

  constructor() {
    this.apollo.subscribe<{ alertRaised: Alert }>({ query: ALERT_RAISED })
      .pipe(takeUntilDestroyed(inject(DestroyRef)))
      .subscribe(({ data }) => {
        this.live.set(true);
        if (data) {
          this.feed.update(f => [data.alertRaised, ...f].slice(0, 50));
          this.worklist.refetch(); // risk scores and alert pills change with the new alert
        }
      });
  }

  refetch() { this.worklist.refetch({ program: this.program() }); }

  ack(alert: Alert) {
    this.apollo.mutate<{ acknowledgeAlert: Alert }>({ mutation: ACK_ALERT, variables: { id: alert.id } })
      .subscribe(({ data }) => data && this.feed.update(f => f.map(a => a.id === alert.id ? data.acknowledgeAlert : a)));
  }
}
