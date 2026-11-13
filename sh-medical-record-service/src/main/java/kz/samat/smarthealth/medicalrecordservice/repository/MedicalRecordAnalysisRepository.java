package kz.samat.smarthealth.medicalrecordservice.repository;

import java.util.Optional;
import java.util.UUID;

import kz.samat.smarthealth.medicalrecordservice.model.entity.MedicalRecordAnalysis;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MedicalRecordAnalysisRepository extends JpaRepository<MedicalRecordAnalysis, UUID> {

    Optional<MedicalRecordAnalysis> findByMedicalRecordId(UUID medicalRecordId);
}
