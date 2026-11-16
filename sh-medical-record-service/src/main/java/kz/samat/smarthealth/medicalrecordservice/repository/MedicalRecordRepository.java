package kz.samat.smarthealth.medicalrecordservice.repository;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import kz.samat.smarthealth.medicalrecordservice.model.entity.MedicalRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface MedicalRecordRepository extends JpaRepository<MedicalRecord, UUID> {

    Optional<MedicalRecord> findByAppointmentId(UUID appointmentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from MedicalRecord r where r.appointmentId = :appointmentId")
    Optional<MedicalRecord> findByAppointmentIdForUpdate(UUID appointmentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from MedicalRecord r where r.id = :id")
    Optional<MedicalRecord> findByIdForUpdate(UUID id);
}
