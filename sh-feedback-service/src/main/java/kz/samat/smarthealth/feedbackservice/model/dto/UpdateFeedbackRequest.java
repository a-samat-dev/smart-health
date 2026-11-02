package kz.samat.smarthealth.feedbackservice.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** Only the text of a feedback can change; it stays about the same doctor. */
@Data
public class UpdateFeedbackRequest {

    @NotBlank
    @Size(max = 2000)
    private String text;
}
