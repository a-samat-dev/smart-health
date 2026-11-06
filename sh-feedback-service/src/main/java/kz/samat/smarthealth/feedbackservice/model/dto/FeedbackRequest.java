package kz.samat.smarthealth.feedbackservice.model.dto;

import java.util.UUID;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** A new rating of a doctor or a clinic, with an optional review. */
@Data
public class FeedbackRequest {

    /** The doctor rated; give either this or clinicId. */
    private UUID doctorId;

    /** The clinic rated; give either this or doctorId. */
    private UUID clinicId;

    /** From 0 to 5 stars. */
    @NotNull
    @Min(0)
    @Max(5)
    private Short rating;

    /** What the visit was like; optional. */
    @Size(max = 2000)
    private String text;

    @AssertTrue(message = "give either doctorId or clinicId")
    public boolean isAboutOneThing() {
        return (doctorId == null) != (clinicId == null);
    }
}
