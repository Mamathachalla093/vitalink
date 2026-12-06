package com.vitalink.telemetry;

/** Vital signs with their LOINC codes and UCUM units (FHIR Observation compatible). */
public enum VitalSign {
    SPO2("59408-5", "%", 50, 100),
    HEART_RATE("8867-4", "/min", 20, 250),
    SYSTOLIC_BP("8480-6", "mm[Hg]", 50, 260),
    DIASTOLIC_BP("8462-4", "mm[Hg]", 30, 160),
    BODY_WEIGHT("29463-7", "kg", 20, 350),
    GLUCOSE("2339-0", "mg/dL", 20, 600);

    private final String loinc;
    private final String unit;
    private final double physiologicalMin;
    private final double physiologicalMax;

    VitalSign(String loinc, String unit, double min, double max) {
        this.loinc = loinc;
        this.unit = unit;
        this.physiologicalMin = min;
        this.physiologicalMax = max;
    }

    public String loinc() { return loinc; }
    public String unit() { return unit; }

    /** Rejects sensor artefacts (e.g. SpO2 of 0 when the finger slips out) before they reach clinicians. */
    public boolean isPlausible(double value) { return value >= physiologicalMin && value <= physiologicalMax; }
}
