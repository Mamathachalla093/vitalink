package com.vitalink.engagement;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Locality RPM rates (vitalink.engagement.*). Defaults are approximate 2026 national averages. */
@ConfigurationProperties(prefix = "vitalink.engagement")
public record EngagementProperties(@DefaultValue("48") double deviceSupply16Days,
                                   @DefaultValue("48") double deviceSupply2To15,
                                   @DefaultValue("54") double management20Min,
                                   @DefaultValue("26") double management10Min) {

    public BillingFees fees() {
        return new BillingFees(deviceSupply16Days, deviceSupply2To15, management20Min, management10Min);
    }
}
