package com.vitalink.alerting;

import com.vitalink.telemetry.VitalSign;

import java.util.Map;

/**
 * Simple deterioration score (0..1) from the latest vitals, inspired by NEWS2 bands.
 * Used to sort the care-team worklist so the sickest patients surface first.
 */
public final class RiskScorer {
    private RiskScorer() {}

    public static double score(Map<VitalSign, Double> latest) {
        int points = 0;
        Double spo2 = latest.get(VitalSign.SPO2);
        if (spo2 != null) points += spo2 <= 91 ? 3 : spo2 <= 93 ? 2 : spo2 <= 95 ? 1 : 0;
        Double hr = latest.get(VitalSign.HEART_RATE);
        if (hr != null) points += (hr <= 40 || hr >= 131) ? 3 : (hr >= 111) ? 2 : (hr <= 50 || hr >= 91) ? 1 : 0;
        Double sys = latest.get(VitalSign.SYSTOLIC_BP);
        if (sys != null) points += (sys <= 90 || sys >= 220) ? 3 : sys <= 100 ? 2 : (sys <= 110 || sys >= 180) ? 1 : 0;
        return Math.min(1.0, points / 9.0);
    }
}
