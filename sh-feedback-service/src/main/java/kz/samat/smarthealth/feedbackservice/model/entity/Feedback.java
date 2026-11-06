package kz.samat.smarthealth.feedbackservice.model.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** A user's rating of a doctor or a clinic, with what they wrote about it. */
@Entity
@Table(name = "feedbacks")
@Getter
@Setter
@NoArgsConstructor
public class Feedback {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID authorId;

    /** The author's name when the feedback was written. */
    @Column(nullable = false, updatable = false)
    private String authorName;

    /** Set when the feedback is about a doctor; then clinicId is null. */
    @Column(updatable = false)
    private UUID doctorId;

    /** The doctor's name when the feedback was written. */
    @Column(updatable = false)
    private String doctorName;

    /** Set when the feedback is about a clinic; then doctorId is null. */
    @Column(updatable = false)
    private UUID clinicId;

    /** The clinic's name when the feedback was written. */
    @Column(updatable = false)
    private String clinicName;

    /** The review; optional. */
    private String text;

    /** From 0 to 5 stars. Null only on feedback written before ratings existed. */
    private Short rating;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;
}
