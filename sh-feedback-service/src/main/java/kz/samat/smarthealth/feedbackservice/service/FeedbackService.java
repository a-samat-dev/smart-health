package kz.samat.smarthealth.feedbackservice.service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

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
import kz.samat.smarthealth.feedbackservice.model.dto.UserDto;
import kz.samat.smarthealth.feedbackservice.model.entity.Feedback;
import kz.samat.smarthealth.feedbackservice.repository.FeedbackRepository;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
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
     * Saves the author's rating of an active doctor or clinic. Only patients rate, and never a clinic they
     * manage; doctors and administrators are not patients, so they cannot rate at all.
     */
    @Transactional
    public FeedbackResponse createFeedback(CurrentUser author, FeedbackRequest request) {
        if (!author.isPatient()) {
            throw new ForbiddenException(author.isAdmin()
                    ? "Administrators cannot leave feedback"
                    : "Only patients can leave feedback");
        }
        UUID authorId = author.id();
        Feedback feedback = new Feedback();
        if (request.getDoctorId() != null) {
            if (authorId.equals(request.getDoctorId())) {
                throw new BadRequestException("You cannot leave feedback about yourself");
            }
            DoctorDto doctor = doctorClient.getDoctor(request.getDoctorId());
            feedback.setDoctorId(doctor.userId());
        } else {
            ClinicDto clinic = clinicClient.getClinic(request.getClinicId());
            if (!clinic.isActive()) {
                throw new ClinicNotFoundException(clinic.id());
            }
            if (clinic.adminIds().contains(authorId)) {
                throw new BadRequestException("You cannot leave feedback about a clinic you manage");
            }
            feedback.setClinicId(clinic.id());
        }
        feedback.setAuthorId(authorId);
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
    public FeedbackResponse updateFeedback(UUID id, CurrentUser currentUser, UpdateFeedbackRequest request) {
        Feedback feedback = findManagedFeedback(id, currentUser);
        feedback.setRating(request.getRating());
        feedback.setText(text(request.getText()));
        return toResponse(feedbackRepository.saveAndFlush(feedback));
    }

    @Transactional
    public void deleteFeedback(UUID id, CurrentUser currentUser) {
        feedbackRepository.delete(findManagedFeedback(id, currentUser));
    }

    /** A doctor's feedback, newest first. Anyone can read it, signed in or not. */
    @Transactional(readOnly = true)
    public PageResponse<FeedbackResponse> getDoctorFeedback(UUID doctorId, int page, int size) {
        return toPage(feedbackRepository.findByDoctorId(doctorId, PageRequest.of(page, size, NEWEST_FIRST)));
    }

    /** A clinic's feedback, newest first. Anyone can read it, signed in or not. */
    @Transactional(readOnly = true)
    public PageResponse<FeedbackResponse> getClinicFeedback(UUID clinicId, int page, int size) {
        return toPage(feedbackRepository.findByClinicId(clinicId, PageRequest.of(page, size, NEWEST_FIRST)));
    }

    @Transactional(readOnly = true)
    public RatingResponse getDoctorRating(UUID doctorId) {
        return rating(feedbackRepository.rateDoctor(doctorId));
    }

    @Transactional(readOnly = true)
    public RatingResponse getClinicRating(UUID clinicId) {
        return rating(feedbackRepository.rateClinic(clinicId));
    }

    /** The feedback a user wrote, newest first. Only the user and administrators can list it. */
    @Transactional(readOnly = true)
    public PageResponse<FeedbackResponse> getAuthorFeedback(UUID authorId, CurrentUser currentUser, int page, int size) {
        if (!authorId.equals(currentUser.id()) && !currentUser.isAdmin()) {
            throw new ForbiddenException("You can only list your own feedback");
        }
        return toPage(feedbackRepository.findByAuthorId(authorId, PageRequest.of(page, size, NEWEST_FIRST)));
    }

    /** The author changes or deletes their feedback, and administrators, who manage all of it, can too. */
    private Feedback findManagedFeedback(UUID id, CurrentUser currentUser) {
        Feedback feedback = findFeedback(id);
        if (!feedback.getAuthorId().equals(currentUser.id()) && !currentUser.isAdmin()) {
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
        return toResponses(List.of(feedback)).getFirst();
    }

    private PageResponse<FeedbackResponse> toPage(Page<Feedback> page) {
        return PageResponse.of(new PageImpl<>(toResponses(page.getContent()), page.getPageable(), page.getTotalElements()));
    }

    /**
     * The feedback with the names of its authors, doctors and clinics, which the services that own them keep:
     * one lookup per service for a whole page. A name that cannot be looked up stays null.
     */
    private List<FeedbackResponse> toResponses(List<Feedback> feedbacks) {
        Map<UUID, UserDto> authors = userClient.getUsers(ids(feedbacks, Feedback::getAuthorId));
        Map<UUID, DoctorDto> doctors = doctorClient.getDoctors(ids(feedbacks, Feedback::getDoctorId));
        Map<UUID, ClinicDto> clinics = clinicClient.getClinics(ids(feedbacks, Feedback::getClinicId));
        return feedbacks.stream().map(feedback -> {
            FeedbackResponse response = modelMapper.map(feedback, FeedbackResponse.class);
            UserDto author = authors.get(feedback.getAuthorId());
            DoctorDto doctor = feedback.getDoctorId() == null ? null : doctors.get(feedback.getDoctorId());
            ClinicDto clinic = feedback.getClinicId() == null ? null : clinics.get(feedback.getClinicId());
            response.setAuthorName(author == null ? null : author.fullName());
            response.setDoctorName(doctor == null ? null : doctor.fullName());
            response.setClinicName(clinic == null ? null : clinic.name());
            return response;
        }).toList();
    }

    private static Set<UUID> ids(List<Feedback> feedbacks, Function<Feedback, UUID> id) {
        return feedbacks.stream().map(id).filter(Objects::nonNull).collect(Collectors.toSet());
    }
}
