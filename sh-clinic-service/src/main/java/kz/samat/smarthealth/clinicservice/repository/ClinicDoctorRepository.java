package kz.samat.smarthealth.clinicservice.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import kz.samat.smarthealth.clinicservice.model.entity.ClinicDoctor;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClinicDoctorRepository extends JpaRepository<ClinicDoctor, UUID> {

    List<ClinicDoctor> findByClinicIdOrderByDoctorName(UUID clinicId);

    List<ClinicDoctor> findByDoctorIdOrderByClinicName(UUID doctorId);

    Optional<ClinicDoctor> findByClinicIdAndDoctorId(UUID clinicId, UUID doctorId);

    boolean existsByClinicIdAndDoctorId(UUID clinicId, UUID doctorId);

    long countByClinicId(UUID clinicId);
}
