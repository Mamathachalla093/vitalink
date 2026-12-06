package com.vitalink.engagement;

/** How the care team reached the patient. PHONE and VIDEO are real-time; SMS and PORTAL are not. */
public enum TouchChannel {
    PHONE(true), VIDEO(true), SMS(false), PORTAL(false);

    private final boolean realTime;

    TouchChannel(boolean realTime) { this.realTime = realTime; }

    public boolean isRealTime() { return realTime; }
}
