package com.vitalink.patient;

import com.vitalink.shared.DomainException;
import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.UUID;

/** Aggregate root of the Patient context. */
@Entity
@Table(name = "patient")
public class Patient {
    @Id
    private UUID id;
    private String tenantId;
    private String mrn;
    private String givenName;
    private String familyName;
    private LocalDate birthDate;
    @Enumerated(EnumType.STRING)
    private CareProgram careProgram;
    private Instant createdAt;
    @Version
    private long version;

    protected Patient() {}

    public static Patient enroll(String tenantId, String mrn, String givenName, String familyName,
                                 LocalDate birthDate, CareProgram program) {
        if (birthDate.isAfter(LocalDate.now())) throw new DomainException("Birth date cannot be in the future");
        if (mrn == null || !mrn.matches("[A-Z0-9-]{4,32}")) throw new DomainException("MRN must be 4-32 chars [A-Z0-9-]");
        var p = new Patient();
        p.id = UUID.randomUUID();
        p.tenantId = tenantId;
        p.mrn = mrn;
        p.givenName = givenName.strip();
        p.familyName = familyName.strip();
        p.birthDate = birthDate;
        p.careProgram = program;
        p.createdAt = Instant.now();
        return p;
    }

    public int ageYears() { return Period.between(birthDate, LocalDate.now()).getYears(); }
    public String getDisplayName() { return familyName + ", " + givenName; }

    public UUID getId() { return id; }
    public String getTenantId() { return tenantId; }
    public String getMrn() { return mrn; }
    public String getGivenName() { return givenName; }
    public String getFamilyName() { return familyName; }
    public LocalDate getBirthDate() { return birthDate; }
    public CareProgram getCareProgram() { return careProgram; }
    public Instant getCreatedAt() { return createdAt; }
}
