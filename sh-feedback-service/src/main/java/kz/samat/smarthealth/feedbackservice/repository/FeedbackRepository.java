package kz.samat.smarthealth.feedbackservice.repository;

import java.util.UUID;

import kz.samat.smarthealth.feedbackservice.model.entity.Feedback;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FeedbackRepository extends JpaRepository<Feedback, UUID> {

    Page<Feedback> findByDoctorId(UUID doctorId, Pageable pageable);

    Page<Feedback> findByClinicId(UUID clinicId, Pageable pageable);

    Page<Feedback> findByAuthorId(UUID authorId, Pageable pageable);

    /** The average rating and how many ratings it is over, as [average, count]; feedback without one is left out. */
    @Query("select avg(f.rating), count(f.rating) from Feedback f where f.doctorId = :doctorId and f.rating is not null")
    Object[] rateDoctor(UUID doctorId);

    @Query("select avg(f.rating), count(f.rating) from Feedback f where f.clinicId = :clinicId and f.rating is not null")
    Object[] rateClinic(UUID clinicId);
}
