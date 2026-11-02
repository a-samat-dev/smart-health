package kz.samat.smarthealth.feedbackservice.repository;

import java.util.UUID;

import kz.samat.smarthealth.feedbackservice.model.entity.Feedback;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FeedbackRepository extends JpaRepository<Feedback, UUID> {

    Page<Feedback> findByDoctorId(UUID doctorId, Pageable pageable);

    Page<Feedback> findByAuthorId(UUID authorId, Pageable pageable);
}
