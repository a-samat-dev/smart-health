package kz.samat.smarthealth.feedbackservice.model.dto;

import java.time.Instant;
import java.util.UUID;

import lombok.Data;

@Data
public class FeedbackResponse {

    private UUID id;

    private UUID authorId;

    private String authorName;

    private UUID doctorId;

    private String doctorName;

    /** Set instead of doctorId when the feedback is about a clinic. */
    private UUID clinicId;

    private String clinicName;

    /** Null when the author left only a rating. */
    private String text;

    /** From 0 to 5 stars; null on feedback written before ratings existed. */
    private Short rating;

    private Instant createdAt;

    private Instant updatedAt;
}
