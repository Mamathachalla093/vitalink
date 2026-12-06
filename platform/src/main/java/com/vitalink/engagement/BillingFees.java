package com.vitalink.engagement;

/**
 * Monthly Medicare RPM amounts used to size revenue. Defaults are approximate 2026 national
 * averages; each organisation should load its own locality rates from the CMS fee schedule.
 *
 * @param deviceSupply16Days   CPT 99454 (16+ days of readings)
 * @param deviceSupply2To15    CPT 99445 (2-15 days of readings, new in 2026)
 * @param management20Min      CPT 99457 (20+ minutes, with a real-time interactive contact)
 * @param management10Min      CPT 99470 (10-19 minutes, new in 2026)
 */
public record BillingFees(double deviceSupply16Days, double deviceSupply2To15,
                          double management20Min, double management10Min) {

    public static final BillingFees NATIONAL_AVERAGE_2026 = new BillingFees(48, 48, 54, 26);

    public BillingFees {
        if (deviceSupply16Days < 0 || deviceSupply2To15 < 0 || management20Min < 0 || management10Min < 0) {
            throw new IllegalArgumentException("Fees cannot be negative");
        }
    }
}
