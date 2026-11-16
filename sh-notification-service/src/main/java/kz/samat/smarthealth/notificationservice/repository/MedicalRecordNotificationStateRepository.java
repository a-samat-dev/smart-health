package kz.samat.smarthealth.notificationservice.repository;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import kz.samat.smarthealth.notificationservice.model.entity.MedicalRecordNotificationState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface MedicalRecordNotificationStateRepository extends JpaRepository<MedicalRecordNotificationState, UUID> {

    @Modifying
    @Query(value = "insert into notification_service.medical_record_notification_states (medical_record_id) "
            + "values (:id) on conflict do nothing", nativeQuery = true)
    void createIfMissing(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from MedicalRecordNotificationState s where s.medicalRecordId = :id")
    Optional<MedicalRecordNotificationState> findForUpdate(UUID id);
}
