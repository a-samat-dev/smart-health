package kz.samat.smarthealth.clinicservice.service;

import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import kz.samat.smarthealth.clinicservice.exception.BadRequestException;
import kz.samat.smarthealth.clinicservice.exception.ClinicNotFoundException;
import kz.samat.smarthealth.clinicservice.exception.ForbiddenException;
import kz.samat.smarthealth.clinicservice.model.dto.AddressDto;
import kz.samat.smarthealth.clinicservice.model.dto.ClinicFilter;
import kz.samat.smarthealth.clinicservice.model.dto.ClinicRequest;
import kz.samat.smarthealth.clinicservice.model.dto.ClinicResponse;
import kz.samat.smarthealth.clinicservice.model.dto.ClinicSummaryResponse;
import kz.samat.smarthealth.clinicservice.model.dto.CurrentUser;
import kz.samat.smarthealth.clinicservice.model.dto.NotificationRequest;
import kz.samat.smarthealth.clinicservice.model.dto.PageResponse;
import kz.samat.smarthealth.clinicservice.model.entity.Clinic;
import kz.samat.smarthealth.clinicservice.model.entity.ClinicStatus;
import kz.samat.smarthealth.clinicservice.repository.ClinicDoctorRepository;
import kz.samat.smarthealth.clinicservice.repository.ClinicRepository;
import kz.samat.smarthealth.clinicservice.repository.ClinicSpecifications;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class ClinicService {

    private static final Sort BY_NAME = Sort.by("name", "id");

    private final ClinicRepository clinicRepository;
    private final ClinicDoctorRepository clinicDoctorRepository;
    private final UserClient userClient;
    private final NotificationClient notificationClient;
    private final ModelMapper modelMapper;

    /**
     * Creates a clinic awaiting an administrator's approval, managed by its creator. The creator becomes a
     * CLINIC_ADMIN in sh-user-service last: if that call fails, the clinic is rolled back. Administrators only
     * administer, so they cannot create clinics.
     */
    @Transactional
    public ClinicResponse createClinic(CurrentUser currentUser, ClinicRequest request) {
        if (currentUser.isAdmin()) {
            throw new ForbiddenException(UserClient.ADMIN_CANNOT_CREATE_CLINICS);
        }
        Clinic clinic = new Clinic();
        applyRequest(request, clinic);
        clinic.getAdminIds().add(currentUser.id());
        Clinic saved = clinicRepository.saveAndFlush(clinic);
        userClient.makeClinicAdmin(currentUser.id());
        return toResponse(saved);
    }

    /**
     * Clinics sorted by name. Everyone gets active ones; administrators can ask for a status, and managed lists
     * the caller's own clinics whatever their status.
     */
    @Transactional(readOnly = true)
    public PageResponse<ClinicResponse> getClinics(ClinicFilter filter, CurrentUser currentUser, int page, int size) {
        if (!filter.isManaged() && (!currentUser.isAdmin() || filter.getStatus() == null)) {
            filter.setStatus(ClinicStatus.ACTIVE);
        }
        return PageResponse.of(clinicRepository.findAll(ClinicSpecifications.matching(filter, currentUser.id()),
                PageRequest.of(page, size, BY_NAME)).map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public ClinicResponse getClinic(UUID id, CurrentUser currentUser) {
        return toResponse(findVisibleClinic(id, currentUser));
    }

    /** Replaces the clinic's profile. Only its admins and administrators. */
    @Transactional
    public ClinicResponse updateClinic(UUID id, CurrentUser currentUser, ClinicRequest request) {
        Clinic clinic = findManagedClinic(id, currentUser);
        applyRequest(request, clinic);
        // Flushing sets updatedAt before the response is built.
        return toResponse(clinicRepository.saveAndFlush(clinic));
    }

    /** Approves or rejects a new clinic, or deactivates or reactivates one, and tells its admins. Only administrators. */
    @Transactional
    public ClinicResponse updateStatus(UUID id, CurrentUser currentUser, ClinicStatus status) {
        if (!currentUser.isAdmin()) {
            throw new ForbiddenException("Only administrators can approve or deactivate clinics");
        }
        if (status == ClinicStatus.PENDING) {
            throw new BadRequestException("The status can be set to ACTIVE or INACTIVE");
        }
        Clinic clinic = findClinic(id);
        ClinicStatus previous = clinic.getStatus();
        clinic.setStatus(status);
        ClinicResponse response = toResponse(clinicRepository.saveAndFlush(clinic));
        if (previous != status) {
            for (UUID adminId : clinic.getAdminIds()) {
                notificationClient.notify(statusNotification(adminId, clinic, previous));
            }
        }
        return response;
    }

    private static NotificationRequest statusNotification(UUID adminId, Clinic clinic, ClinicStatus previous) {
        if (clinic.getStatus() == ClinicStatus.ACTIVE) {
            return new NotificationRequest(adminId, "CLINIC_APPROVED", clinic.getName() + " is active",
                    "Patients can now find the clinic, and you can invite doctors.", clinicLink(clinic));
        }
        if (previous == ClinicStatus.PENDING) {
            return new NotificationRequest(adminId, "CLINIC_REJECTED", clinic.getName() + " was not approved",
                    "Check the clinic's profile, then contact support to find out why.", clinicLink(clinic));
        }
        return new NotificationRequest(adminId, "CLINIC_DEACTIVATED", clinic.getName() + " was deactivated",
                "Patients can no longer find the clinic or book its doctors there.", clinicLink(clinic));
    }

    /** For other services: any clinic's name, status and admins. */
    @Transactional(readOnly = true)
    public ClinicSummaryResponse getSummary(UUID id) {
        return toSummary(findClinic(id));
    }

    /** For other services: the clinics with these ids, whatever their status. Unknown ids are left out. */
    @Transactional(readOnly = true)
    public List<ClinicSummaryResponse> getSummaries(Set<UUID> ids) {
        return clinicRepository.findAllById(ids).stream().map(ClinicService::toSummary).toList();
    }

    private static ClinicSummaryResponse toSummary(Clinic clinic) {
        return new ClinicSummaryResponse(clinic.getId(), clinic.getName(), clinic.getStatus(),
                clinic.getAdminIds().stream().sorted().toList());
    }

    /** An active clinic; one awaiting approval or deactivated only for its admins and administrators. */
    Clinic findVisibleClinic(UUID id, CurrentUser currentUser) {
        Clinic clinic = findClinic(id);
        if (clinic.getStatus() != ClinicStatus.ACTIVE && !currentUser.manages(clinic)) {
            throw new ClinicNotFoundException(id);
        }
        return clinic;
    }

    /** A clinic the caller manages: one of their own, or any clinic for an administrator. */
    Clinic findManagedClinic(UUID id, CurrentUser currentUser) {
        Clinic clinic = findVisibleClinic(id, currentUser);
        if (!currentUser.manages(clinic)) {
            throw new ForbiddenException("Only the clinic's admins can do this");
        }
        return clinic;
    }

    Clinic findClinic(UUID id) {
        return clinicRepository.findById(id).orElseThrow(() -> new ClinicNotFoundException(id));
    }

    static String clinicLink(Clinic clinic) {
        return "/clinics/" + clinic.getId();
    }

    private static void applyRequest(ClinicRequest request, Clinic clinic) {
        if (!ZoneId.getAvailableZoneIds().contains(request.getTimeZone())) {
            throw new BadRequestException("Unknown time zone " + request.getTimeZone());
        }
        clinic.setName(request.getName().strip());
        clinic.setDescription(request.getDescription().strip());
        clinic.setCountry(request.getAddress().getCountry().strip());
        clinic.setCity(request.getAddress().getCity().strip());
        clinic.setStreet(request.getAddress().getStreet().strip());
        clinic.setHouseNumber(request.getAddress().getHouseNumber().strip());
        clinic.setContactEmail(request.getContactEmail().strip());
        clinic.setContactPhone(request.getContactPhone().strip());
        clinic.setWebsite(StringUtils.hasText(request.getWebsite()) ? request.getWebsite().strip() : null);
        clinic.setTimeZone(request.getTimeZone());
    }

    static AddressDto address(Clinic clinic) {
        return new AddressDto(clinic.getCountry(), clinic.getCity(), clinic.getStreet(), clinic.getHouseNumber());
    }

    private ClinicResponse toResponse(Clinic clinic) {
        ClinicResponse response = modelMapper.map(clinic, ClinicResponse.class);
        // The entity keeps the address in its own columns; the API nests it, as for doctors.
        response.setAddress(address(clinic));
        response.setAdminIds(clinic.getAdminIds().stream().sorted().toList());
        response.setDoctorCount(clinicDoctorRepository.countByClinicId(clinic.getId()));
        return response;
    }
}
