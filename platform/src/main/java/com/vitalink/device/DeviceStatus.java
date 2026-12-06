package com.vitalink.device;

import java.util.Set;

/** Device lifecycle as an explicit state machine; illegal transitions are rejected by the aggregate. */
public enum DeviceStatus {
    REGISTERED, ACTIVE, SUSPENDED, RETIRED;

    public boolean canTransitionTo(DeviceStatus target) {
        return switch (this) {
            case REGISTERED -> Set.of(ACTIVE, RETIRED).contains(target);
            case ACTIVE -> Set.of(SUSPENDED, RETIRED).contains(target);
            case SUSPENDED -> Set.of(ACTIVE, RETIRED).contains(target);
            case RETIRED -> false;
        };
    }
}
