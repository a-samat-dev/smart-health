package kz.samat.smarthealth.feedbackservice.model.dto;

/** A doctor's or clinic's average rating, from 0 to 5, over count ratings; null when nobody has rated yet. */
public record RatingResponse(Double average, long count) {
}
