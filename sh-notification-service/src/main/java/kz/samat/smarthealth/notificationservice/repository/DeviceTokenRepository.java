package kz.samat.smarthealth.notificationservice.repository;

import java.util.List;
import java.util.UUID;

import kz.samat.smarthealth.notificationservice.model.entity.DeviceToken;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeviceTokenRepository extends JpaRepository<DeviceToken, String> {

    List<DeviceToken> findByUserId(UUID userId);
}
