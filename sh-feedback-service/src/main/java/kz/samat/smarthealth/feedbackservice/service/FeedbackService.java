package kz.samat.smarthealth.feedbackservice.service;

import java.util.UUID;

import kz.samat.smarthealth.feedbackservice.exception.BadRequestException;
import kz.samat.smarthealth.feedbackservice.exception.ClinicNotFoundException;
import kz.samat.smarthealth.feedbackservice.exception.FeedbackNotFoundException;
import kz.samat.smarthealth.feedbackservice.exception.ForbiddenException;
import kz.samat.smarthealth.feedbackservice.model.dto.ClinicDto;
import kz.samat.smarthealth.feedbackservice.model.dto.CurrentUser;
import kz.samat.smarthealth.feedbackservice.model.dto.DoctorDto;
import kz.samat.smarthealth.feedbackservice.model.dto.FeedbackRequest;
import kz.samat.smarthealth.feedbackservice.model.dto.FeedbackResponse;
import kz.samat.smarthealth.feedbackservice.model.dto.PageResponse;
import kz.samat.smarthealth.feedbackservice.model.dto.RatingResponse;
import kz.samat.smarthealth.feedbackservice.model.dto.UpdateFeedbackRequest;
import kz.samat.smarthealth.feedbackservice.model.entity.Feedback;
import kz.samat.smarthealth.feedbackservice.repository.FeedbackRepository;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FeedbackService {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final FeedbackRepository feedbackRepository;
    private final DoctorClient doctorClient;
    private final ClinicClient clinicClient;
    private final UserClient userClient;
    private final ModelMapper modelMapper;

    /**
     * Saves the author's rating of an active doctor or clinic. Nobody can rate themselves or a clinic they
     * manage, and administrators, who only administer, cannot rate at all.
     */
    @Transactional
    public FeedbackResponse createFeedback(CurrentUser author, FeedbackRequest request) {
        if (author.isAdmin()) {
            throw new ForbiddenException("Administrators cannot leave feedback");
        }
        UUID authorId = author.id();
        Feedback feedback = new Feedback();
        if (request.getDoctorId() != null) {
            if (authorId.equals(request.getDoctorId())) {
                throw new BadRequestException("You cannot leave feedback about yourself");
            }
            DoctorDto doctor = doctorClient.getDoctor(request.getDoctorId());
            feedback.setDoctorId(doctor.userId());
            feedback.setDoctorName(doctor.fullName());
        } else {
            ClinicDto clinic = clinicClient.getClinic(request.getClinicId());
            if (!clinic.isActive()) {
                throw new ClinicNotFoundException(clinic.id());
            }
            if (clinic.adminIds().contains(authorId)) {
                throw new BadRequestException("You cannot leave feedback about a clinic you manage");
            }
            feedback.setClinicId(clinic.id());
            feedback.setClinicName(clinic.name());
        }
        feedback.setAuthorId(authorId);
        feedback.setAuthorName(userClient.getUser(authorId).fullName());
        feedback.setRating(request.getRating());
        feedback.setText(text(request.getText()));
        // Flushing sets createdAt and updatedAt before the response is built.
        return toResponse(feedbackRepository.saveAndFlush(feedback));
    }

    @Transactional(readOnly = true)
    public FeedbackResponse getFeedback(UUID id) {
        return toResponse(findFeedback(id));
    }

    @Transactional
    public FeedbackResponse updateFeedback(UUID id, UUID currentUserId, UpdateFeedbackRequest request) {
        Feedback feedback = findOwnFeedback(id, currentUserId);
        feedback.setRating(request.getRating());
        feedback.setText(text(request.getText()));
        return toResponse(feedbackRepository.saveAndFlush(feedback));
    }

    @Transactional
    public void deleteFeedback(UUID id, UUID currentUserId) {
        feedbackRepository.delete(findOwnFeedback(id, currentUserId));
    }

    /** A doctor's feedback, newest first. Anyone can read it, signed in or not. */
    @Transactional(readOnly = true)
    public PageResponse<FeedbackResponse> getDoctorFeedback(UUID doctorId, int page, int size) {
        return PageResponse.of(feedbackRepository.findByDoctorId(doctorId, PageRequest.of(page, size, NEWEST_FIRST))
                .map(this::toResponse));
    }

    /** A clinic's feedback, newest first. Anyone can read it, signed in or not. */
    @Transactional(readOnly = true)
    public PageResponse<FeedbackResponse> getClinicFeedback(UUID clinicId, int page, int size) {
        return PageResponse.of(feedbackRepository.findByClinicId(clinicId, PageRequest.of(page, size, NEWEST_FIRST))
                .map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public RatingResponse getDoctorRating(UUID doctorId) {
        return rating(feedbackRepository.rateDoctor(doctorId));
    }

    @Transactional(readOnly = true)
    public RatingResponse getClinicRating(UUID clinicId) {
        return rating(feedbackRepository.rateClinic(clinicId));
    }

    /** The feedback a user wrote, newest first. Only the user can list theirs. */
    @Transactional(readOnly = true)
    public PageResponse<FeedbackResponse> getAuthorFeedback(UUID authorId, UUID currentUserId, int page, int size) {
        if (!authorId.equals(currentUserId)) {
            throw new ForbiddenException("You can only list your own feedback");
        }
        return PageResponse.of(feedbackRepository.findByAuthorId(authorId, PageRequest.of(page, size, NEWEST_FIRST))
                .map(this::toResponse));
    }

    /** Only the author can change or delete their feedback. */
    private Feedback findOwnFeedback(UUID id, UUID currentUserId) {
        Feedback feedback = findFeedback(id);
        if (!feedback.getAuthorId().equals(currentUserId)) {
            throw new ForbiddenException("You can only change your own feedback");
        }
        return feedback;
    }

    private Feedback findFeedback(UUID id) {
        return feedbackRepository.findById(id).orElseThrow(() -> new FeedbackNotFoundException(id));
    }

    /** Rounded to one decimal place, such as 4.3. */
    private static RatingResponse rating(Object[] row) {
        // A single-row aggregate comes back wrapped in another array.
        Object[] values = row.length == 1 && row[0] instanceof Object[] inner ? inner : row;
        Number average = (Number) values[0];
        long count = ((Number) values[1]).longValue();
        return new RatingResponse(average == null ? null : Math.round(average.doubleValue() * 10) / 10.0, count);
    }

    private static String text(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private FeedbackResponse toResponse(Feedback feedback) {
        return modelMapper.map(feedback, FeedbackResponse.class);
    }
}
