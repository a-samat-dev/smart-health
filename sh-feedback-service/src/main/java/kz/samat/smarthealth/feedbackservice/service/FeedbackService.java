package kz.samat.smarthealth.feedbackservice.service;

import java.util.UUID;

import kz.samat.smarthealth.feedbackservice.exception.BadRequestException;
import kz.samat.smarthealth.feedbackservice.exception.FeedbackNotFoundException;
import kz.samat.smarthealth.feedbackservice.exception.ForbiddenException;
import kz.samat.smarthealth.feedbackservice.model.dto.DoctorDto;
import kz.samat.smarthealth.feedbackservice.model.dto.FeedbackRequest;
import kz.samat.smarthealth.feedbackservice.model.dto.FeedbackResponse;
import kz.samat.smarthealth.feedbackservice.model.dto.PageResponse;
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
    private final UserClient userClient;
    private final ModelMapper modelMapper;

    /** Saves the author's feedback about a doctor. Nobody can leave feedback about themselves. */
    @Transactional
    public FeedbackResponse createFeedback(UUID authorId, FeedbackRequest request) {
        if (authorId.equals(request.getDoctorId())) {
            throw new BadRequestException("You cannot leave feedback about yourself");
        }
        DoctorDto doctor = doctorClient.getDoctor(request.getDoctorId());

        Feedback feedback = new Feedback();
        feedback.setAuthorId(authorId);
        feedback.setAuthorName(userClient.getUser(authorId).fullName());
        feedback.setDoctorId(doctor.userId());
        feedback.setDoctorName(doctor.fullName());
        feedback.setText(request.getText().strip());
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
        feedback.setText(request.getText().strip());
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

    private FeedbackResponse toResponse(Feedback feedback) {
        return modelMapper.map(feedback, FeedbackResponse.class);
    }
}
