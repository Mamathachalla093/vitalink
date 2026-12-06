import { Component, inject, input, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Apollo } from 'apollo-angular';
import { ASK_COPILOT, CopilotAnswer } from '../core/operations';

/** Clinical copilot chat: grounded answers with citations, switchable RAG engine (Spring AI vs LangChain4j). */
@Component({
  selector: 'vl-copilot',
  imports: [FormsModule, DecimalPipe],
  template: `
    <div class="panel">
      <h2>Clinical Copilot</h2>
      <p class="muted">Answers come only from the approved knowledge base (device IFUs, care protocols, SOPs) and,
        when a patient is in scope, their de-identified recent vitals.</p>
      <form (ngSubmit)="ask()">
        <textarea [(ngModel)]="question" name="q" rows="3" placeholder="e.g. Patient's oximeter shows E-07 — what should they do?"></textarea>
        <div class="row">
          <label>Patient ID <input [(ngModel)]="patient" name="p" placeholder="optional UUID" /></label>
          <label>Engine
            <select [(ngModel)]="engine" name="e">
              <option value="SPRING_AI">Spring AI (hybrid + rerank)</option>
              <option value="LANGCHAIN4J">LangChain4j (AiServices)</option>
            </select>
          </label>
          <button [disabled]="loading() || !question">{{ loading() ? 'Thinking…' : 'Ask' }}</button>
        </div>
      </form>
    </div>

    @if (error()) { <div class="panel err">{{ error() }}</div> }
    @for (turn of history(); track $index) {
      <div class="panel turn">
        <div class="q">{{ turn.q }}</div>
        <div class="a">{{ turn.a.answer }}</div>
        <div class="muted small">{{ turn.a.engine }} · {{ turn.a.latencyMs }} ms
          @if (turn.a.redactionsApplied) { · {{ turn.a.redactionsApplied }} PHI items redacted before the model }</div>
        <ol class="cites">
          @for (c of turn.a.citations; track $index) {
            <li><strong>{{ c.source }}</strong> @if (c.section) { <span class="muted">— {{ c.section }}</span> }
              <span class="muted small">({{ c.score | number:'1.3-3' }})</span><div class="small">{{ c.snippet }}</div></li>
          }
        </ol>
      </div>
    }
  `,
  styles: [`
    textarea { width: 100%; font: inherit; padding: 8px; border: 1px solid var(--line); border-radius: 8px; }
    .row { display: flex; gap: 16px; align-items: center; margin-top: 8px; }
    input, select { font: inherit; padding: 4px 6px; margin-left: 6px; }
    .turn { margin-top: 12px; } .q { font-weight: 600; margin-bottom: 8px; } .a { white-space: pre-wrap; line-height: 1.5; }
    .cites { font-size: 13px; } .small { font-size: 12px; } .err { color: var(--crit); margin-top: 12px; }
  `],
})
export class CopilotComponent {
  private readonly apollo = inject(Apollo);
  readonly patientId = input<string>(); // from ?patientId= (component input binding)
  question = '';
  patient = '';
  engine: 'SPRING_AI' | 'LANGCHAIN4J' = 'SPRING_AI';
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly history = signal<{ q: string; a: CopilotAnswer }[]>([]);

  ngOnInit() { this.patient = this.patientId() ?? ''; }

  ask() {
    const q = this.question.trim();
    if (!q) return;
    this.loading.set(true);
    this.error.set(null);
    this.apollo.query<{ askCopilot: CopilotAnswer }>({
      query: ASK_COPILOT, fetchPolicy: 'no-cache',
      variables: { q, patientId: this.patient || null, engine: this.engine },
    }).subscribe({
      next: ({ data }) => { this.history.update(h => [{ q, a: data.askCopilot }, ...h]); this.question = ''; this.loading.set(false); },
      error: e => { this.error.set(e.message); this.loading.set(false); },
    });
  }
}
