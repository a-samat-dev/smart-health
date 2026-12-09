package kz.samat.smarthealth.doctorservice.service;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import kz.samat.smarthealth.doctorservice.exception.BadRequestException;
import kz.samat.smarthealth.doctorservice.exception.DoctorAlreadyExistsException;
import kz.samat.smarthealth.doctorservice.exception.DoctorNotFoundException;
import kz.samat.smarthealth.doctorservice.exception.ForbiddenException;
import kz.samat.smarthealth.doctorservice.exception.LicenseNumberTakenException;
import kz.samat.smarthealth.doctorservice.model.dto.CurrentUser;
import kz.samat.smarthealth.doctorservice.model.dto.DoctorFilter;
import kz.samat.smarthealth.doctorservice.model.dto.DoctorNameRequest;
import kz.samat.smarthealth.doctorservice.model.dto.DoctorRequest;
import kz.samat.smarthealth.doctorservice.model.dto.DoctorResponse;
import kz.samat.smarthealth.doctorservice.model.dto.LocationResponse;
import kz.samat.smarthealth.doctorservice.model.dto.NotificationRequest;
import kz.samat.smarthealth.doctorservice.model.dto.PageResponse;
import kz.samat.smarthealth.doctorservice.model.dto.SpecializationResponse;
import kz.samat.smarthealth.doctorservice.model.dto.UserDto;
import kz.samat.smarthealth.doctorservice.model.entity.Doctor;
import kz.samat.smarthealth.doctorservice.model.entity.DoctorStatus;
import kz.samat.smarthealth.doctorservice.model.entity.Specialization;
import kz.samat.smarthealth.doctorservice.repository.DoctorRepository;
import kz.samat.smarthealth.doctorservice.repository.DoctorSpecifications;
import kz.samat.smarthealth.doctorservice.repository.SpecializationRepository;
import kz.samat.smarthealth.doctorservice.util.PdfUtils;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class DoctorService {

    private static final Sort BY_NAME = Sort.by("lastName", "firstName", "userId");

    private final DoctorRepository doctorRepository;
    private final SpecializationRepository specializationRepository;
    private final LicenseStorageService licenseStorageService;
    private final UserClient userClient;
    private final NotificationClient notificationClient;
    private final ModelMapper modelMapper;

    /**
     * Registers the doctor's profile, waiting for an administrator's approval. Only accounts that signed up as
     * doctors in sh-user-service can: a patient cannot become a doctor, and administrators only administer. The
     * doctor account is confirmed in sh-user-service last, once the profile is saved; if that call fails, the
     * profile is rolled back.
     */
    @Transactional
    public DoctorResponse createDoctor(CurrentUser currentUser, DoctorRequest request, MultipartFile licenseFile) {
        if (currentUser.isAdmin()) {
            throw new ForbiddenException(UserClient.ADMIN_CANNOT_REGISTER);
        }
        UUID userId = currentUser.id();
        if (doctorRepository.existsById(userId)) {
            throw new DoctorAlreadyExistsException();
        }
        checkLicenseFile(licenseFile);
        Doctor doctor = new Doctor();
        doctor.setUserId(userId);
        applyRequest(request, doctor);

        UserDto user = userClient.getUser(userId);
        if (user.minor()) {
            throw new ForbiddenException(UserClient.MINOR_CANNOT_REGISTER);
        }
        if (!user.isDoctor()) {
            throw new ForbiddenException(UserClient.PATIENT_CANNOT_REGISTER);
        }
        doctor.setFirstName(user.firstName());
        doctor.setLastName(user.lastName());
        doctor.setLicenseFileUrl(licenseStorageService.store(userId, licenseFile));
        Doctor saved = doctorRepository.saveAndFlush(doctor);

        userClient.makeDoctor(userId);
        return toResponse(saved);
    }

    /** An active doctor; one waiting for approval or deactivated only for themselves and administrators. */
    @Transactional(readOnly = true)
    public DoctorResponse getDoctor(UUID userId, CurrentUser currentUser) {
        return toResponse(findVisibleDoctor(userId, currentUser));
    }

    /** Doctors sorted by name, narrowed by the filter. Only administrators see doctors that are not active. */
    @Transactional(readOnly = true)
    public PageResponse<DoctorResponse> getDoctors(DoctorFilter filter, CurrentUser currentUser, int page, int size) {
        if (!currentUser.isAdmin() || filter.getStatus() == null) {
            filter.setStatus(DoctorStatus.ACTIVE);
        }
        return PageResponse.of(doctorRepository.findAll(DoctorSpecifications.matching(filter), PageRequest.of(page, size, BY_NAME))
                .map(this::toResponse));
    }

    /** For other services: the doctors with these ids, whatever their status. Unknown ids are left out. */
    @Transactional(readOnly = true)
    public List<DoctorResponse> getAnyDoctors(Set<UUID> ids) {
        return doctorRepository.findAllById(ids).stream().map(this::toResponse).toList();
    }

    /**
     * Copies a doctor's new name from sh-user-service, which owns it; this service keeps it to search and sort
     * doctors by name.
     */
    @Transactional
    public void updateName(UUID userId, DoctorNameRequest request) {
        Doctor doctor = findDoctor(userId);
        doctor.setFirstName(request.firstName());
        doctor.setLastName(request.lastName());
        doctorRepository.save(doctor);
    }

    /** Approves or rejects a new doctor, or deactivates or reactivates one, and tells them. Only administrators. */
    @Transactional
    public DoctorResponse updateStatus(UUID userId, CurrentUser currentUser, DoctorStatus status) {
        if (!currentUser.isAdmin()) {
            throw new ForbiddenException("Only administrators can approve or deactivate doctors");
        }
        if (status == DoctorStatus.PENDING) {
            throw new BadRequestException("The status can be set to ACTIVE or INACTIVE");
        }
        Doctor doctor = findDoctor(userId);
        DoctorStatus previous = doctor.getStatus();
        doctor.setStatus(status);
        DoctorResponse response = toResponse(doctorRepository.saveAndFlush(doctor));
        if (previous != status) {
            notificationClient.notify(statusNotification(userId, previous, status));
        }
        return response;
    }

    private static NotificationRequest statusNotification(UUID userId, DoctorStatus previous, DoctorStatus status) {
        if (status == DoctorStatus.ACTIVE) {
            return new NotificationRequest(userId, "DOCTOR_APPROVED", "Your doctor profile is active",
                    "Patients can now find you and book appointments.", "/profile");
        }
        if (previous == DoctorStatus.PENDING) {
            return new NotificationRequest(userId, "DOCTOR_REJECTED", "Your doctor registration was not approved",
                    "Check your profile and license file, then contact support to find out why.", "/profile");
        }
        return new NotificationRequest(userId, "DOCTOR_DEACTIVATED", "Your doctor profile was deactivated",
                "Patients can no longer find you or book new appointments. Contact support to find out why.", "/profile");
    }

    /** The countries and cities where doctors practise, for choosing filters that will find someone. */
    @Transactional(readOnly = true)
    public List<LocationResponse> getLocations() {
        Map<String, List<String>> citiesByCountry = new LinkedHashMap<>();
        for (Object[] row : doctorRepository.findCountriesAndCities()) {
            citiesByCountry.computeIfAbsent((String) row[0], country -> new ArrayList<>()).add((String) row[1]);
        }
        return citiesByCountry.entrySet().stream()
                .map(entry -> new LocationResponse(entry.getKey(), entry.getValue()))
                .toList();
    }

    @Transactional
    public DoctorResponse updateDoctor(UUID userId, CurrentUser currentUser, DoctorRequest request) {
        Doctor doctor = findManagedDoctor(userId, currentUser);
        applyRequest(request, doctor);
        // Flushing sets updatedAt before the response is built.
        return toResponse(doctorRepository.saveAndFlush(doctor));
    }

    @Transactional
    public void updateLicenseFile(UUID userId, CurrentUser currentUser, MultipartFile licenseFile) {
        Doctor doctor = findManagedDoctor(userId, currentUser);
        checkLicenseFile(licenseFile);
        doctor.setLicenseFileUrl(licenseStorageService.store(userId, licenseFile));
        // The link stays the same, so this is what marks the profile as changed.
        doctor.setUpdatedAt(Instant.now());
        doctorRepository.save(doctor);
    }

    @Transactional(readOnly = true)
    public byte[] getLicenseFile(UUID userId, CurrentUser currentUser) {
        return licenseStorageService.read(findVisibleDoctor(userId, currentUser).getLicenseFileUrl());
    }

    /** Copies the request onto the doctor, after the checks the field annotations cannot do. */
    private void applyRequest(DoctorRequest request, Doctor doctor) {
        if (!ZoneId.getAvailableZoneIds().contains(request.getTimeZone())) {
            throw new BadRequestException("Unknown time zone " + request.getTimeZone());
        }
        if (!request.getWorkingHours().getEnd().isAfter(request.getWorkingHours().getStart())) {
            throw new BadRequestException("Working hours must end after they start");
        }
        if (doctorRepository.existsByLicenseNumberAndUserIdNot(request.getLicenseNumber(), doctor.getUserId())) {
            throw new LicenseNumberTakenException(request.getLicenseNumber());
        }

        modelMapper.map(request, doctor);
        doctor.getDaysOff().clear();
        doctor.getDaysOff().addAll(request.getDaysOff());
        doctor.getSpecializations().clear();
        doctor.getSpecializations().addAll(findSpecializations(request.getSpecializationIds()));
    }

    private List<Specialization> findSpecializations(Set<Integer> ids) {
        List<Specialization> found = specializationRepository.findAllById(ids);
        if (found.size() != ids.size()) {
            List<Integer> unknown = ids.stream()
                    .filter(id -> found.stream().noneMatch(specialization -> specialization.getId().equals(id)))
                    .sorted()
                    .toList();
            throw new BadRequestException("Unknown specialization ids: " + unknown);
        }
        return found;
    }

    private static void checkLicenseFile(MultipartFile licenseFile) {
        if (!PdfUtils.isPdf(licenseFile)) {
            throw new BadRequestException("The license file must be a PDF");
        }
    }

    private Doctor findDoctor(UUID userId) {
        return doctorRepository.findById(userId).orElseThrow(() -> new DoctorNotFoundException(userId));
    }

    /** Hidden doctors answer 404, as if they did not exist, except to themselves and administrators. */
    private Doctor findVisibleDoctor(UUID userId, CurrentUser currentUser) {
        Doctor doctor = findDoctor(userId);
        if (doctor.getStatus() != DoctorStatus.ACTIVE && !currentUser.is(userId) && !currentUser.isAdmin()) {
            throw new DoctorNotFoundException(userId);
        }
        return doctor;
    }

    /** Doctors change their own profile and license file; administrators manage every doctor's. */
    private Doctor findManagedDoctor(UUID userId, CurrentUser currentUser) {
        if (!currentUser.is(userId) && !currentUser.isAdmin()) {
            throw new ForbiddenException("You can only access your own doctor profile");
        }
        return findDoctor(userId);
    }

    private DoctorResponse toResponse(Doctor doctor) {
        DoctorResponse response = modelMapper.map(doctor, DoctorResponse.class);
        // A profile that was just built has its specializations in no particular order.
        response.getSpecializations().sort(Comparator.comparing(SpecializationResponse::getName));
        return response;
    }
}
