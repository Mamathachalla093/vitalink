import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ApolloTestingController, ApolloTestingModule } from 'apollo-angular/testing';
import { DashboardComponent } from './dashboard.component';
import { WORKLIST } from '../core/operations';

describe('DashboardComponent', () => {
  it('ranks patients by risk score, highest first', () => {
    TestBed.configureTestingModule({ imports: [DashboardComponent, ApolloTestingModule], providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(DashboardComponent);
    const ctrl = TestBed.inject(ApolloTestingController);
    fixture.detectChanges();
    ctrl.expectOne(WORKLIST).flush({ data: { patients: { totalCount: 2, items: [
      { __typename: 'Patient', id: '1', mrn: 'A', displayName: 'Low, Risk', careProgram: 'COPD', riskScore: 0.1, latestVitals: [], openAlerts: [], devices: [] },
      { __typename: 'Patient', id: '2', mrn: 'B', displayName: 'High, Risk', careProgram: 'COPD', riskScore: 0.8, latestVitals: [], openAlerts: [], devices: [] },
    ] } } });
    fixture.detectChanges();
    expect(fixture.componentInstance.ranked().map(p => p.id)).toEqual(['2', '1']);
  });
});
