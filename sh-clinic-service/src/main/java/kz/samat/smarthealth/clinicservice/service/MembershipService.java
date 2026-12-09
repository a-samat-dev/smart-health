package kz.samat.smarthealth.clinicservice.service;

import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

import kz.samat.smarthealth.clinicservice.exception.BadRequestException;
import kz.samat.smarthealth.clinicservice.exception.ConflictException;
import kz.samat.smarthealth.clinicservice.exception.ForbiddenException;
import kz.samat.smarthealth.clinicservice.exception.MembershipNotFoundException;
import kz.samat.smarthealth.clinicservice.exception.RequestNotFoundException;
import kz.samat.smarthealth.clinicservice.model.dto.ClinicDoctorResponse;
import kz.samat.smarthealth.clinicservice.model.dto.ClinicScheduleResponse;
import kz.samat.smarthealth.clinicservice.model.dto.CreateMembershipRequest;
import kz.samat.smarthealth.clinicservice.model.dto.CurrentUser;
import kz.samat.smarthealth.clinicservice.model.dto.DoctorDto;
import kz.samat.smarthealth.clinicservice.model.dto.MembershipRequestResponse;
import kz.samat.smarthealth.clinicservice.model.dto.NotificationRequest;
import kz.samat.smarthealth.clinicservice.model.dto.PageResponse;
import kz.samat.smarthealth.clinicservice.model.dto.WorkingHoursDto;
import kz.samat.smarthealth.clinicservice.model.dto.WorkingHoursRequest;
import kz.samat.smarthealth.clinicservice.model.entity.Clinic;
import kz.samat.smarthealth.clinicservice.model.entity.ClinicDoctor;
import kz.samat.smarthealth.clinicservice.model.entity.ClinicStatus;
import kz.samat.smarthealth.clinicservice.model.entity.MembershipRequest;
import kz.samat.smarthealth.clinicservice.model.entity.RequestDirection;
import kz.samat.smarthealth.clinicservice.model.entity.RequestStatus;
import kz.samat.smarthealth.clinicservice.repository.ClinicDoctorRepository;
import kz.samat.smarthealth.clinicservice.repository.MembershipRequestRepository;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static kz.samat.smarthealth.clinicservice.service.ClinicService.address;
import static kz.samat.smarthealth.clinicservice.service.ClinicService.clinicLink;

/**
 * Which doctors work at which clinics, their hours there, and the requests that bring them together: a clinic
 * inviting a doctor, or a doctor asking to join. Both sides are told about every request, answer and change.
 */
@Service
@RequiredArgsConstructor
public class MembershipService {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    /** Where a doctor manages their clinics in the web app. */
    private static final String DOCTOR_CLINICS_LINK = "/profile#clinics";

    private final ClinicService clinicService;
    private final ClinicDoctorRepository clinicDoctorRepository;
    private final MembershipRequestRepository requestRepository;
    private final DoctorClient doctorClient;
    private final NotificationClient notificationClient;
    private final ModelMapper modelMapper;

    /** The doctors working at a clinic, by name. */
    @Transactional(readOnly = true)
    public List<ClinicDoctorResponse> getClinicDoctors(UUID clinicId, CurrentUser currentUser) {
        clinicService.findVisibleClinic(clinicId, currentUser);
        // sh-doctor-service owns the names, so the doctors are sorted once their names are known.
        return toResponses(clinicDoctorRepository.findByClinicId(clinicId)).stream()
                .sorted(Comparator.comparing(ClinicDoctorResponse::getDoctorName, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(ClinicDoctorResponse::getDoctorId))
                .toList();
    }

    /** The clinics a doctor works at. Others only see active clinics; the doctor and administrators see all. */
    @Transactional(readOnly = true)
    public List<ClinicDoctorResponse> getDoctorClinics(UUID doctorId, CurrentUser currentUser) {
        boolean seesAll = currentUser.is(doctorId) || currentUser.isAdmin();
        return toResponses(clinicDoctorRepository.findByDoctorIdOrderByClinicName(doctorId).stream()
                .filter(membership -> seesAll || membership.getClinic().getStatus() == ClinicStatus.ACTIVE)
                .toList());
    }

    /**
     * Sets a doctor's hours at a clinic. The doctor, the clinic's admins or an administrator may; the other side
     * is told.
     */
    @Transactional
    public ClinicDoctorResponse updateWorkingHours(UUID clinicId, UUID doctorId, CurrentUser currentUser,
                                                   WorkingHoursRequest request) {
        ClinicDoctor membership = findMembership(clinicId, doctorId);
        Clinic clinic = membership.getClinic();
        boolean byDoctor = currentUser.is(doctorId);
        if (!byDoctor && !currentUser.manages(clinic)) {
            throw new ForbiddenException("Only the doctor and the clinic's admins can change the doctor's hours there");
        }
        WorkingHoursDto hours = request.getWorkingHours();
        if (!hours.getEnd().isAfter(hours.getStart())) {
            throw new BadRequestException("Working hours must end after they start");
        }
        membership.setWorkStart(hours.getStart());
        membership.setWorkEnd(hours.getEnd());
        membership.getDaysOff().clear();
        membership.getDaysOff().addAll(request.getDaysOff());
        ClinicDoctorResponse response = toResponses(List.of(clinicDoctorRepository.saveAndFlush(membership))).getFirst();

        String what = "Hours at " + clinic.getName() + " are now " + hours.getStart() + " – " + hours.getEnd() + ".";
        if (byDoctor) {
            notifyAdmins(clinic, "CLINIC_HOURS_CHANGED", doctorTitle(response.getDoctorName()) + " changed their hours", what);
        } else {
            notificationClient.notify(new NotificationRequest(doctorId, "CLINIC_HOURS_CHANGED",
                    clinic.getName() + " changed your hours", what, DOCTOR_CLINICS_LINK));
        }
        return response;
    }

    /** A doctor leaves a clinic, or one of its admins or an administrator removes them; the other side is told. */
    @Transactional
    public void removeDoctor(UUID clinicId, UUID doctorId, CurrentUser currentUser) {
        ClinicDoctor membership = findMembership(clinicId, doctorId);
        Clinic clinic = membership.getClinic();
        boolean byDoctor = currentUser.is(doctorId);
        if (!byDoctor && !currentUser.manages(clinic)) {
            throw new ForbiddenException("Only the doctor and the clinic's admins can end the doctor's work there");
        }
        clinicDoctorRepository.delete(membership);
        if (byDoctor) {
            notifyAdmins(clinic, "CLINIC_DOCTOR_LEFT", doctorTitle(doctorClient.getName(doctorId)) + " left " + clinic.getName(),
                    "Patients can no longer book them at the clinic.");
        } else {
            notificationClient.notify(new NotificationRequest(doctorId, "CLINIC_DOCTOR_REMOVED",
                    clinic.getName() + " removed you",
                    "You no longer work at " + clinic.getName() + "; patients cannot book you there.", DOCTOR_CLINICS_LINK));
        }
    }

    /**
     * The clinic's admins, or an administrator for any clinic, invite a doctor, or a doctor asks to join a clinic.
     * Both must be active, the doctor must not work there already, and there may be one pending request per
     * doctor and clinic.
     */
    @Transactional
    public MembershipRequestResponse createRequest(CreateMembershipRequest request, CurrentUser currentUser) {
        Clinic clinic = clinicService.findVisibleClinic(request.getClinicId(), currentUser);
        RequestDirection direction;
        if (currentUser.manages(clinic)) {
            direction = RequestDirection.INVITATION;
        } else if (currentUser.is(request.getDoctorId())) {
            direction = RequestDirection.APPLICATION;
        } else {
            throw new ForbiddenException("Only the clinic's admins can invite doctors, and only doctors can ask to join");
        }
        if (clinic.getStatus() != ClinicStatus.ACTIVE) {
            throw new BadRequestException("The clinic is waiting for an administrator's approval or was deactivated");
        }
        DoctorDto doctor = doctorClient.getActiveDoctor(request.getDoctorId());
        if (clinicDoctorRepository.existsByClinicIdAndDoctorId(clinic.getId(), doctor.userId())) {
            throw new ConflictException("Dr. " + doctor.fullName() + " already works at " + clinic.getName());
        }
        if (requestRepository.existsByClinicIdAndDoctorIdAndStatus(clinic.getId(), doctor.userId(), RequestStatus.PENDING)) {
            throw new ConflictException("There is already a pending request between Dr. " + doctor.fullName()
                    + " and " + clinic.getName());
        }

        MembershipRequest membershipRequest = new MembershipRequest();
        membershipRequest.setClinic(clinic);
        membershipRequest.setDoctorId(doctor.userId());
        membershipRequest.setDirection(direction);
        membershipRequest.setMessage(request.getMessage() == null || request.getMessage().isBlank() ? null : request.getMessage().strip());
        membershipRequest.setCreatedBy(currentUser.id());
        MembershipRequestResponse response = toResponse(requestRepository.saveAndFlush(membershipRequest), doctor.fullName());

        String message = membershipRequest.getMessage() == null ? "" : " They wrote: \"" + membershipRequest.getMessage() + "\"";
        if (direction == RequestDirection.INVITATION) {
            notificationClient.notify(new NotificationRequest(doctor.userId(), "CLINIC_INVITATION",
                    clinic.getName() + " invites you to join",
                    "Accept to see patients at " + clinic.getName() + "." + message, DOCTOR_CLINICS_LINK));
        } else {
            notifyAdmins(clinic, "CLINIC_APPLICATION", "Dr. " + doctor.fullName() + " asks to join " + clinic.getName(),
                    "Accept to add them to the clinic's doctors." + message);
        }
        return response;
    }

    /**
     * A clinic's requests, when its admin asks, or a doctor's, when the doctor asks; administrators see any
     * clinic's and doctor's. Both directions, newest first, optionally of one status.
     */
    @Transactional(readOnly = true)
    public PageResponse<MembershipRequestResponse> getRequests(UUID clinicId, UUID doctorId, RequestStatus status,
                                                               CurrentUser currentUser, int page, int size) {
        if ((clinicId == null) == (doctorId == null)) {
            throw new BadRequestException("Give either clinicId or doctorId");
        }
        PageRequest pageable = PageRequest.of(page, size, NEWEST_FIRST);
        Page<MembershipRequest> found;
        if (clinicId != null) {
            clinicService.findManagedClinic(clinicId, currentUser);
            found = status == null
                    ? requestRepository.findByClinicId(clinicId, pageable)
                    : requestRepository.findByClinicIdAndStatus(clinicId, status, pageable);
        } else {
            if (!currentUser.is(doctorId) && !currentUser.isAdmin()) {
                throw new ForbiddenException("You can only see your own requests");
            }
            found = status == null
                    ? requestRepository.findByDoctorId(doctorId, pageable)
                    : requestRepository.findByDoctorIdAndStatus(doctorId, status, pageable);
        }
        Map<UUID, DoctorDto> doctors = doctorClient.getDoctors(
                found.getContent().stream().map(MembershipRequest::getDoctorId).collect(Collectors.toSet()));
        return PageResponse.of(found.map(request -> toResponse(request, fullName(doctors.get(request.getDoctorId())))));
    }

    /**
     * Answers a pending request: the side that was asked accepts or declines, the side that asked cancels. An
     * administrator answers for the clinic. Accepting adds the doctor to the clinic with their usual hours, which
     * either side can change later.
     */
    @Transactional
    public MembershipRequestResponse decide(UUID requestId, RequestStatus decision, CurrentUser currentUser) {
        MembershipRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new RequestNotFoundException(requestId));
        Clinic clinic = request.getClinic();
        boolean isDoctor = currentUser.is(request.getDoctorId());
        boolean isClinicAdmin = currentUser.manages(clinic);
        if (!isDoctor && !isClinicAdmin) {
            throw new RequestNotFoundException(requestId);
        }
        if (request.getStatus() != RequestStatus.PENDING) {
            throw new ConflictException("The request was already " + request.getStatus().name().toLowerCase());
        }
        boolean askedSide = request.getDirection() == RequestDirection.INVITATION ? isDoctor : isClinicAdmin;
        boolean askingSide = request.getDirection() == RequestDirection.INVITATION ? isClinicAdmin : isDoctor;
        switch (decision) {
            case ACCEPTED, DECLINED -> {
                if (!askedSide) {
                    throw new ForbiddenException("Only the side that was asked can accept or decline");
                }
            }
            case CANCELLED -> {
                if (!askingSide) {
                    throw new ForbiddenException("Only the side that asked can cancel");
                }
            }
            default -> throw new BadRequestException("The status can be ACCEPTED, DECLINED or CANCELLED");
        }
        String doctorName;
        if (decision == RequestStatus.ACCEPTED) {
            if (clinic.getStatus() != ClinicStatus.ACTIVE) {
                throw new BadRequestException("The clinic is waiting for an administrator's approval or was deactivated");
            }
            DoctorDto doctor = doctorClient.getActiveDoctor(request.getDoctorId());
            addDoctor(clinic, doctor);
            doctorName = doctor.fullName();
        } else {
            doctorName = doctorClient.getName(request.getDoctorId());
        }
        request.setStatus(decision);
        request.setDecidedAt(Instant.now());
        MembershipRequestResponse response = toResponse(requestRepository.saveAndFlush(request), doctorName);
        notifyDecision(request, decision, doctorName);
        return response;
    }

    /** For sh-appointment-service: a doctor's hours at a clinic, to book them there. */
    @Transactional(readOnly = true)
    public ClinicScheduleResponse getSchedule(UUID clinicId, UUID doctorId) {
        ClinicDoctor membership = findMembership(clinicId, doctorId);
        Clinic clinic = membership.getClinic();
        return new ClinicScheduleResponse(clinic.getId(), clinic.getName(), clinic.getStatus(), doctorId,
                hours(membership), new TreeSet<>(membership.getDaysOff()), clinic.getTimeZone());
    }

    private void addDoctor(Clinic clinic, DoctorDto doctor) {
        if (clinicDoctorRepository.existsByClinicIdAndDoctorId(clinic.getId(), doctor.userId())) {
            return;
        }
        ClinicDoctor membership = new ClinicDoctor();
        membership.setClinic(clinic);
        membership.setDoctorId(doctor.userId());
        membership.setWorkStart(doctor.workingHours().getStart());
        membership.setWorkEnd(doctor.workingHours().getEnd());
        membership.getDaysOff().addAll(doctor.daysOff() == null ? Set.of() : doctor.daysOff());
        clinicDoctorRepository.save(membership);
    }

    /** Tells the side that asked about an answer, or the side that was asked about a cancellation. */
    private void notifyDecision(MembershipRequest request, RequestStatus decision, String doctorName) {
        Clinic clinic = request.getClinic();
        boolean tellDoctor = (request.getDirection() == RequestDirection.APPLICATION) != (decision == RequestStatus.CANCELLED);
        String doctor = doctorTitle(doctorName);
        String type = "CLINIC_REQUEST_" + decision.name();
        String title = switch (decision) {
            case ACCEPTED -> tellDoctor ? "You joined " + clinic.getName() : doctor + " joined " + clinic.getName();
            case DECLINED -> tellDoctor
                    ? clinic.getName() + " declined your request"
                    : doctor + " declined the invitation to " + clinic.getName();
            default -> tellDoctor
                    ? clinic.getName() + " withdrew its invitation"
                    : doctor + " withdrew their request to join " + clinic.getName();
        };
        String message = decision == RequestStatus.ACCEPTED
                ? "Patients can book at the clinic in the doctor's usual hours. Change them there if they differ."
                : "Nothing changes at the clinic.";
        if (tellDoctor) {
            notificationClient.notify(new NotificationRequest(request.getDoctorId(), type, title, message, DOCTOR_CLINICS_LINK));
        } else {
            notifyAdmins(clinic, type, title, message);
        }
    }

    private void notifyAdmins(Clinic clinic, String type, String title, String message) {
        Collection<UUID> adminIds = clinic.getAdminIds();
        for (UUID adminId : adminIds) {
            notificationClient.notify(new NotificationRequest(adminId, type, title, message, clinicLink(clinic)));
        }
    }

    private ClinicDoctor findMembership(UUID clinicId, UUID doctorId) {
        return clinicDoctorRepository.findByClinicIdAndDoctorId(clinicId, doctorId)
                .orElseThrow(() -> new MembershipNotFoundException(clinicId, doctorId));
    }

    private static WorkingHoursDto hours(ClinicDoctor membership) {
        WorkingHoursDto hours = new WorkingHoursDto();
        hours.setStart(membership.getWorkStart());
        hours.setEnd(membership.getWorkEnd());
        return hours;
    }

    /** "Dr. Aigerim Nurlanova", or "A doctor" while sh-doctor-service cannot be reached. */
    private static String doctorTitle(String doctorName) {
        return doctorName == null ? "A doctor" : "Dr. " + doctorName;
    }

    private static String fullName(DoctorDto doctor) {
        return doctor == null ? null : doctor.fullName();
    }

    /** The memberships, with the doctors' names and specializations from sh-doctor-service, looked up at once. */
    private List<ClinicDoctorResponse> toResponses(List<ClinicDoctor> memberships) {
        Map<UUID, DoctorDto> doctors = doctorClient.getDoctors(
                memberships.stream().map(ClinicDoctor::getDoctorId).collect(Collectors.toSet()));
        return memberships.stream().map(membership -> toResponse(membership, doctors.get(membership.getDoctorId()))).toList();
    }

    private ClinicDoctorResponse toResponse(ClinicDoctor membership, DoctorDto doctor) {
        ClinicDoctorResponse response = modelMapper.map(membership, ClinicDoctorResponse.class);
        if (doctor != null) {
            response.setDoctorName(doctor.fullName());
            response.setSpecializations(doctor.specializationNames());
        }
        Clinic clinic = membership.getClinic();
        response.setClinicId(clinic.getId());
        response.setClinicName(clinic.getName());
        response.setClinicStatus(clinic.getStatus());
        response.setClinicAddress(address(clinic));
        response.setTimeZone(clinic.getTimeZone());
        response.setWorkingHours(hours(membership));
        response.setDaysOff(new TreeSet<>(membership.getDaysOff()));
        return response;
    }

    private MembershipRequestResponse toResponse(MembershipRequest request, String doctorName) {
        MembershipRequestResponse response = modelMapper.map(request, MembershipRequestResponse.class);
        response.setDoctorName(doctorName);
        response.setClinicId(request.getClinic().getId());
        response.setClinicName(request.getClinic().getName());
        return response;
    }
}
