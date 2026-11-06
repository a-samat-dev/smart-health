package kz.samat.smarthealth.feedbackservice.model.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** The rating and the review can change; the feedback stays about the same doctor or clinic. */
@Data
public class UpdateFeedbackRequest {

    @NotNull
    @Min(0)
    @Max(5)
    private Short rating;

    @Size(max = 2000)
    private String text;
}
