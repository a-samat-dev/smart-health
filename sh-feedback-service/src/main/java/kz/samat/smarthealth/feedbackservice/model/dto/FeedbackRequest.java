package kz.samat.smarthealth.feedbackservice.model.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** A new feedback. There is no rating: it will be worked out from the text later. */
@Data
public class FeedbackRequest {

    @NotNull
    private UUID doctorId;

    @NotBlank
    @Size(max = 2000)
    private String text;
}
