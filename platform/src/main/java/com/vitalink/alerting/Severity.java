package com.vitalink.alerting;

public enum Severity {
    INFO, WARNING, CRITICAL;

    public boolean atLeast(Severity other) { return compareTo(other) >= 0; }
}
