package kz.samat.smarthealth.clinicservice.repository;

import java.util.UUID;

import kz.samat.smarthealth.clinicservice.model.entity.Clinic;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ClinicRepository extends JpaRepository<Clinic, UUID>, JpaSpecificationExecutor<Clinic> {
}
