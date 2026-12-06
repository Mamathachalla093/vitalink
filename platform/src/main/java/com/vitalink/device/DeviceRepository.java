package com.vitalink.device;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeviceRepository extends JpaRepository<Device, UUID> {
    Optional<Device> findByIdAndTenantId(UUID id, String tenantId);
    Optional<Device> findByTenantIdAndSerialNumber(String tenantId, String serialNumber);
    List<Device> findByPatientIdIn(Collection<UUID> patientIds);
    List<Device> findByStatusAndLastSeenAtBeforeAndConnectivityLostAtIsNull(DeviceStatus status, java.time.Instant cutoff);
}
