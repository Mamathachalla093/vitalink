package com.vitalink.engagement;

import com.vitalink.patient.Patient;
import com.vitalink.patient.PatientRepository;
import com.vitalink.patient.PatientService;
import com.vitalink.shared.TenantContext;
import com.vitalink.telemetry.ObservationRepository;
import com.vitalink.telemetry.ReadingStamp;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Engagement context: turns telemetry and logged care time into the monthly Billing & Engagement
 * Radar. Reads other contexts (patient, telemetry) but nothing depends on it, so it stays a leaf
 * and could be extracted into its own service later.
 */
@Service
public class EngagementService {
    private static final int MAX_FIRST = 200;

    private final PatientRepository patients;
    private final PatientService patientService;
    private final ObservationRepository observations;
    private final CareTouchRepository touches;
    private final BillingReadinessEngine engine;
    private final MeterRegistry metrics;

    public EngagementService(PatientRepository patients, PatientService patientService, ObservationRepository observations,
                             CareTouchRepository touches, EngagementProperties properties, MeterRegistry metrics) {
        this.patients = patients;
        this.patientService = patientService;
        this.observations = observations;
        this.touches = touches;
        this.engine = new BillingReadinessEngine(properties.fees());
        this.metrics = metrics;
    }

    @Transactional(readOnly = true)
    public List<BillingReadiness> radar(EngagementStatus status, int first) {
        if (first < 1 || first > MAX_FIRST) throw new IllegalArgumentException("first must be between 1 and " + MAX_FIRST);
        Instant now = Instant.now();
        LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
        BillingPeriod period = BillingPeriod.monthOf(today);
        return engine.evaluate(months(period, now), period, now, today).stream()
                .filter(r -> status == null || r.status() == status)
                .limit(first)
                .toList();
    }

    @Transactional(readOnly = true)
    public EngagementSummary summary() {
        Instant now = Instant.now();
        LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
        BillingPeriod period = BillingPeriod.monthOf(today);
        EngagementSummary s = engine.summarize(engine.evaluate(months(period, now), period, now, today), period, today);
        metrics.gauge("vitalink.engagement.revenue_at_risk", s.revenueAtRisk());
        return s;
    }

    @Transactional
    public CareTouch logTouch(UUID patientId, int minutes, boolean interactive, TouchChannel channel, String loggedBy) {
        Patient patient = patientService.get(patientId);   // tenant-scoped; NotFoundException if not ours
        CareTouch touch = touches.save(CareTouch.log(patient.getTenantId(), patient.getId(), minutes, interactive,
                channel, loggedBy, Instant.now()));
        metrics.counter("vitalink.engagement.care_minutes", "channel", channel.name()).increment(minutes);
        return touch;
    }

    /** Builds one PatientMonth per patient with 4 queries in total, regardless of patient count. */
    private List<PatientMonth> months(BillingPeriod period, Instant now) {
        String tenant = TenantContext.current();
        Instant from = period.start().atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant to = period.end().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

        Map<UUID, Set<LocalDate>> readingDays = new HashMap<>();
        for (ReadingStamp s : observations.readingStamps(tenant, from, to)) {
            readingDays.computeIfAbsent(s.patientId(), k -> new HashSet<>())
                    .add(LocalDate.ofInstant(s.effectiveAt(), ZoneOffset.UTC));
        }
        Map<UUID, Instant> lastReading = new HashMap<>();
        for (ReadingStamp s : observations.lastReadingPerPatient(tenant)) lastReading.put(s.patientId(), s.effectiveAt());

        Map<UUID, Integer> minutes = new HashMap<>();
        Set<UUID> interactive = new HashSet<>();
        for (CareTouch t : touches.findByTenantIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(tenant, from, to)) {
            minutes.merge(t.getPatientId(), t.getMinutes(), Integer::sum);
            if (t.isInteractive()) interactive.add(t.getPatientId());
        }

        List<PatientMonth> result = new ArrayList<>();
        for (Patient p : patients.findByTenantId(tenant, Pageable.unpaged()).getContent()) {
            result.add(new PatientMonth(p.getId(), p.getGivenName(), p.getDisplayName(), p.getCareProgram().name(),
                    p.ageYears(), readingDays.getOrDefault(p.getId(), Set.of()).size(), lastReading.get(p.getId()),
                    minutes.getOrDefault(p.getId(), 0), interactive.contains(p.getId())));
        }
        return result;
    }
}
