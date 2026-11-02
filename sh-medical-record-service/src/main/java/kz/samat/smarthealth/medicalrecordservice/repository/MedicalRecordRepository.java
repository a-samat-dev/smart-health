package kz.samat.smarthealth.medicalrecordservice.repository;

import java.util.Optional;
import java.util.UUID;

import kz.samat.smarthealth.medicalrecordservice.model.entity.MedicalRecord;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MedicalRecordRepository extends JpaRepository<MedicalRecord, UUID> {

    Optional<MedicalRecord> findByAppointmentId(UUID appointmentId);
}
