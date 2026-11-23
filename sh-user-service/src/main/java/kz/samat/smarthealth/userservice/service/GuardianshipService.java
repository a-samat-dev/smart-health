package kz.samat.smarthealth.userservice.service;

import java.util.List;
import java.util.UUID;

import kz.samat.smarthealth.userservice.exception.BadRequestException;
import kz.samat.smarthealth.userservice.exception.ForbiddenException;
import kz.samat.smarthealth.userservice.exception.GuardianshipConflictException;
import kz.samat.smarthealth.userservice.exception.GuardianshipNotFoundException;
import kz.samat.smarthealth.userservice.exception.UserNotFoundException;
import kz.samat.smarthealth.userservice.model.dto.CurrentUser;
import kz.samat.smarthealth.userservice.model.dto.GuardianshipResponse;
import kz.samat.smarthealth.userservice.model.dto.NotificationRequest;
import kz.samat.smarthealth.userservice.model.dto.UserSummaryResponse;
import kz.samat.smarthealth.userservice.model.entity.Guardianship;
import kz.samat.smarthealth.userservice.model.entity.GuardianshipStatus;
import kz.samat.smarthealth.userservice.model.entity.Language;
import kz.samat.smarthealth.userservice.model.entity.Role;
import kz.samat.smarthealth.userservice.model.entity.User;
import kz.samat.smarthealth.userservice.repository.GuardianshipRepository;
import kz.samat.smarthealth.userservice.repository.UserRepository;
import kz.samat.smarthealth.userservice.util.AgeUtils;
import kz.samat.smarthealth.userservice.util.EmailUtils;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Guardians of patients under 18. A dependent finds an adult and asks them; the adult accepts or declines, and
 * can end the guardianship later. A dependent has at most 2 guardians, and a guardian at most 10 dependents.
 */
@Service
@RequiredArgsConstructor
public class GuardianshipService {

    public static final int MAX_GUARDIANS = 2;
    public static final int MAX_DEPENDENTS = 10;

    private static final int MIN_QUERY_LENGTH = 3;
    private static final int MAX_CANDIDATES = 20;
    private static final String DEPENDENTS_LINK = "/dependents";
    private static final String GUARDIANS_LINK = "/guardians";

    private final GuardianshipRepository guardianshipRepository;
    private final UserRepository userRepository;
    private final NotificationClient notificationClient;
    private final ModelMapper modelMapper;

    /**
     * Adults a patient under 18 can ask to be their guardian: the account with this exact email, or those whose
     * name starts with the query. Administrators and other minors are left out.
     */
    @Transactional(readOnly = true)
    public List<UserSummaryResponse> findCandidates(CurrentUser currentUser, String query) {
        checkCanHaveGuardians(findUser(currentUser.id()));
        String text = query == null ? "" : query.strip();
        if (text.length() < MIN_QUERY_LENGTH) {
            throw new BadRequestException("Type at least " + MIN_QUERY_LENGTH + " characters of a name or an email");
        }
        return userRepository.searchByEmailOrName(EmailUtils.normalize(text), text.toLowerCase(), currentUser.id(),
                        Limit.of(MAX_CANDIDATES)).stream()
                .filter(GuardianshipService::canBeGuardian)
                .map(user -> toSummary(user, false))
                .toList();
    }

    /** The caller, a patient under 18, asks the adult to be their guardian. */
    @Transactional
    public GuardianshipResponse createGuardianship(CurrentUser currentUser, UUID guardianId) {
        User dependent = findUser(currentUser.id());
        checkCanHaveGuardians(dependent);
        if (guardianId.equals(dependent.getId())) {
            throw new BadRequestException("You cannot be your own guardian");
        }
        User guardian = findUser(guardianId);
        if (!canBeGuardian(guardian)) {
            throw new BadRequestException("A guardian must be an adult patient");
        }
        if (guardianshipRepository.existsByGuardianIdAndDependentId(guardianId, dependent.getId())) {
            throw new GuardianshipConflictException("You have already asked this person");
        }
        if (guardianshipRepository.countByDependentId(dependent.getId()) >= MAX_GUARDIANS) {
            throw new GuardianshipConflictException("You can have at most " + MAX_GUARDIANS + " guardians");
        }
        checkGuardianHasRoom(guardianId);

        Guardianship guardianship = new Guardianship();
        guardianship.setGuardian(guardian);
        guardianship.setDependent(dependent);
        GuardianshipResponse response = toResponse(guardianshipRepository.saveAndFlush(guardianship));
        notify(guardian, "GUARDIANSHIP_REQUESTED", DEPENDENTS_LINK,
                "New guardian request", fullName(dependent) + " asks you to be their guardian.",
                "Новый запрос на опекунство", fullName(dependent) + " просит вас стать опекуном.");
        return response;
    }

    /** The caller's guardianships, as guardian and as dependent, with requests not answered yet. */
    @Transactional(readOnly = true)
    public List<GuardianshipResponse> getGuardianships(CurrentUser currentUser) {
        return guardianshipRepository.findByUser(currentUser.id()).stream().map(this::toResponse).toList();
    }

    /** The guardian accepts a request; accepting one already accepted changes nothing. */
    @Transactional
    public GuardianshipResponse updateGuardianship(UUID id, CurrentUser currentUser, GuardianshipStatus status) {
        Guardianship guardianship = findGuardianship(id);
        if (!guardianship.getGuardian().getId().equals(currentUser.id())) {
            throw new ForbiddenException("Only the guardian answers a guardian request");
        }
        if (status != GuardianshipStatus.ACCEPTED) {
            throw new BadRequestException("A request can only be accepted; delete it to decline");
        }
        if (guardianship.getStatus() == GuardianshipStatus.ACCEPTED) {
            return toResponse(guardianship);
        }
        checkGuardianHasRoom(currentUser.id());
        guardianship.setStatus(GuardianshipStatus.ACCEPTED);
        GuardianshipResponse response = toResponse(guardianshipRepository.saveAndFlush(guardianship));
        User guardian = guardianship.getGuardian();
        notify(guardianship.getDependent(), "GUARDIANSHIP_ACCEPTED", GUARDIANS_LINK,
                "Guardian request accepted", fullName(guardian) + " is now your guardian.",
                "Запрос на опекунство принят", fullName(guardian) + " теперь ваш опекун.");
        return response;
    }

    /**
     * The guardian declines a request or ends the guardianship; the dependent can only withdraw a request not
     * answered yet. An administrator can remove any.
     */
    @Transactional
    public void deleteGuardianship(UUID id, CurrentUser currentUser) {
        Guardianship guardianship = findGuardianship(id);
        User guardian = guardianship.getGuardian();
        User dependent = guardianship.getDependent();
        boolean byGuardian = guardian.getId().equals(currentUser.id());
        boolean byDependent = dependent.getId().equals(currentUser.id());
        if (!byGuardian && !byDependent && !currentUser.isAdmin()) {
            throw new ForbiddenException("You can only manage your own guardianships");
        }
        if (byDependent && guardianship.getStatus() == GuardianshipStatus.ACCEPTED) {
            throw new ForbiddenException("Only your guardian can end the guardianship");
        }
        guardianshipRepository.delete(guardianship);
        if (byGuardian) {
            notify(dependent, "GUARDIANSHIP_ENDED", GUARDIANS_LINK,
                    "Guardianship ended", fullName(guardian) + " is no longer your guardian.",
                    "Опекунство прекращено", fullName(guardian) + " больше не ваш опекун.");
        }
    }

    /** Whether the user is someone's dependent, which keeps them from becoming a doctor or a clinic admin. */
    @Transactional(readOnly = true)
    public boolean isDependent(UUID userId) {
        return guardianshipRepository.existsByDependentIdAndStatus(userId, GuardianshipStatus.ACCEPTED);
    }

    /** Only patients under 18 have guardians. */
    private static void checkCanHaveGuardians(User user) {
        if (!user.getRoles().contains(Role.PATIENT) || !AgeUtils.isMinor(user.getDateOfBirth())) {
            throw new ForbiddenException("Only patients under 18 can have guardians");
        }
    }

    /** A guardian is an adult who can book appointments: a patient or a doctor, never an administrator. */
    private static boolean canBeGuardian(User user) {
        boolean isPatient = user.getRoles().contains(Role.PATIENT) || user.getRoles().contains(Role.DOCTOR);
        return isPatient && !AgeUtils.isMinor(user.getDateOfBirth());
    }

    private void checkGuardianHasRoom(UUID guardianId) {
        if (guardianshipRepository.countByGuardianIdAndStatus(guardianId, GuardianshipStatus.ACCEPTED) >= MAX_DEPENDENTS) {
            throw new GuardianshipConflictException("A guardian can have at most " + MAX_DEPENDENTS + " dependents");
        }
    }

    /** Tells the user in their own language. */
    private void notify(User user, String type, String link, String title, String message, String titleRu, String messageRu) {
        boolean russian = user.getLanguage() == Language.RU;
        notificationClient.notify(new NotificationRequest(user.getId(), type, russian ? titleRu : title,
                russian ? messageRu : message, link));
    }

    private GuardianshipResponse toResponse(Guardianship guardianship) {
        GuardianshipResponse response = new GuardianshipResponse();
        response.setId(guardianship.getId());
        response.setGuardian(toSummary(guardianship.getGuardian(), false));
        response.setDependent(toSummary(guardianship.getDependent(), true));
        response.setStatus(guardianship.getStatus());
        response.setCreatedAt(guardianship.getCreatedAt());
        response.setUpdatedAt(guardianship.getUpdatedAt());
        return response;
    }

    private UserSummaryResponse toSummary(User user, boolean withDateOfBirth) {
        UserSummaryResponse summary = modelMapper.map(user, UserSummaryResponse.class);
        summary.setHasProfilePicture(user.getProfilePictureType() != null);
        if (!withDateOfBirth) {
            summary.setDateOfBirth(null);
        }
        return summary;
    }

    private static String fullName(User user) {
        return user.getFirstName() + " " + user.getLastName();
    }

    private Guardianship findGuardianship(UUID id) {
        return guardianshipRepository.findById(id).orElseThrow(() -> new GuardianshipNotFoundException(id));
    }

    private User findUser(UUID id) {
        return userRepository.findById(id).orElseThrow(() -> new UserNotFoundException(id));
    }
}
