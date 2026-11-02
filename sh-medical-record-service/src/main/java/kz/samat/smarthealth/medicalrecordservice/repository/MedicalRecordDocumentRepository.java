package kz.samat.smarthealth.medicalrecordservice.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import kz.samat.smarthealth.medicalrecordservice.model.entity.MedicalRecordDocument;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MedicalRecordDocumentRepository extends JpaRepository<MedicalRecordDocument, UUID> {

    List<MedicalRecordDocument> findByMedicalRecordIdOrderByCreatedAt(UUID medicalRecordId);

    Optional<MedicalRecordDocument> findByIdAndMedicalRecordId(UUID id, UUID medicalRecordId);
}
