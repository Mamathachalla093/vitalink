import { Component, computed, inject, input } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { Apollo } from 'apollo-angular';
import { map, switchMap } from 'rxjs';
import { Alert, Observation, PATIENT_DETAIL } from '../core/operations';

interface Detail {
  id: string; mrn: string; displayName: string; careProgram: string; birthDate: string; riskScore: number;
  devices: { id: string; serialNumber: string; type: string; status: string; firmware?: string; lastSeenAt?: string }[];
  openAlerts: Alert[]; observations: Observation[];
}
interface Series { sign: string; unit: string; latest: number; points: string; min: number; max: number; }

@Component({
  selector: 'vl-patient-detail',
  imports: [DatePipe, DecimalPipe, RouterLink],
  template: `
    @if (patient(); as p) {
      <a routerLink="/">← Worklist</a>
      <h1>{{ p.displayName }} <span class="muted">{{ p.mrn }} · {{ p.careProgram }}</span></h1>
      <div class="cards">
        @for (s of series(); track s.sign) {
          <div class="panel">
            <div class="muted small">{{ s.sign }}</div>
            <div class="big">{{ s.latest | number:'1.0-1' }} <small>{{ s.unit }}</small></div>
            <svg viewBox="0 0 200 50" preserveAspectRatio="none"><polyline [attr.points]="s.points" /></svg>
            <div class="muted small">7d range {{ s.min | number:'1.0-1' }}–{{ s.max | number:'1.0-1' }}</div>
          </div>
        }
      </div>
      <div class="two">
        <div class="panel">
          <h3>Open alerts</h3>
          @for (a of p.openAlerts; track a.id) {
            <p><span class="pill" [class]="a.severity">{{ a.severity }}</span> {{ a.message }} <span class="muted small">{{ a.raisedAt | date:'short' }}</span></p>
          } @empty { <p class="muted">None</p> }
          <a [routerLink]="['/copilot']" [queryParams]="{ patientId: p.id }">Ask copilot about this patient →</a>
        </div>
        <div class="panel">
          <h3>Devices</h3>
          <table>
            @for (d of p.devices; track d.id) {
              <tr><td>{{ d.type }}</td><td>{{ d.serialNumber }}</td><td>{{ d.status }}</td><td class="muted small">{{ d.lastSeenAt | date:'short' }}</td></tr>
            }
          </table>
        </div>
      </div>
    } @else { <p class="muted">Loading…</p> }
  `,
  styles: [`
    h1 { font-size: 22px; } h1 .muted { font-size: 14px; font-weight: 400; }
    .cards { display: grid; grid-template-columns: repeat(auto-fill, minmax(200px, 1fr)); gap: 12px; margin-bottom: 16px; }
    .big { font-size: 26px; font-weight: 600; } .small { font-size: 12px; }
    svg { width: 100%; height: 50px; } polyline { fill: none; stroke: var(--accent); stroke-width: 1.5; }
    .two { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }
  `],
})
export class PatientDetailComponent {
  private readonly apollo = inject(Apollo);
  readonly id = input.required<string>();

  readonly patient = toSignal(toObservable(this.id).pipe(
    switchMap(id => this.apollo.watchQuery<{ patient: Detail }>({
      query: PATIENT_DETAIL,
      variables: { id, since: new Date(Date.now() - 7 * 864e5).toISOString() },
      pollInterval: 15_000,
    }).valueChanges),
    map(r => r.data?.patient),
  ));

  /** One sparkline per vital sign, scaled to its own min/max. */
  readonly series = computed<Series[]>(() => {
    const obs = this.patient()?.observations ?? [];
    const bySign = new Map<string, Observation[]>();
    obs.forEach(o => bySign.set(o.vitalSign, [...(bySign.get(o.vitalSign) ?? []), o]));
    return [...bySign.entries()].map(([sign, list]) => {
      const sorted = [...list].sort((a, b) => a.effectiveAt.localeCompare(b.effectiveAt));
      const values = sorted.map(o => o.value);
      const min = Math.min(...values), max = Math.max(...values), span = max - min || 1;
      const points = values.map((v, i) => `${(i / Math.max(1, values.length - 1)) * 200},${48 - ((v - min) / span) * 46}`).join(' ');
      return { sign, unit: sorted[0].unit, latest: values[values.length - 1], points, min, max };
    });
  });
}
