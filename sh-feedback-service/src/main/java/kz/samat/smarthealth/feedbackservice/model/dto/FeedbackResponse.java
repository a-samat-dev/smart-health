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

    private String text;

    /** From 1 to 5, or null while it has not been worked out from the text yet. */
    private Short rating;

    private Instant createdAt;

    private Instant updatedAt;
}
