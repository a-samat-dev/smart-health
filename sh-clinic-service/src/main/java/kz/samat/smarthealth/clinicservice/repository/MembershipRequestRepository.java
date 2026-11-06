package kz.samat.smarthealth.clinicservice.repository;

import java.util.UUID;

import kz.samat.smarthealth.clinicservice.model.entity.MembershipRequest;
import kz.samat.smarthealth.clinicservice.model.entity.RequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MembershipRequestRepository extends JpaRepository<MembershipRequest, UUID> {

    boolean existsByClinicIdAndDoctorIdAndStatus(UUID clinicId, UUID doctorId, RequestStatus status);

    Page<MembershipRequest> findByClinicId(UUID clinicId, Pageable pageable);

    Page<MembershipRequest> findByClinicIdAndStatus(UUID clinicId, RequestStatus status, Pageable pageable);

    Page<MembershipRequest> findByDoctorId(UUID doctorId, Pageable pageable);

    Page<MembershipRequest> findByDoctorIdAndStatus(UUID doctorId, RequestStatus status, Pageable pageable);
}
