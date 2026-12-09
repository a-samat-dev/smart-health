package kz.samat.smarthealth.appointmentservice.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

import kz.samat.smarthealth.appointmentservice.config.AppointmentProperties;
import kz.samat.smarthealth.appointmentservice.exception.AppointmentNotFoundException;
import kz.samat.smarthealth.appointmentservice.exception.BadRequestException;
import kz.samat.smarthealth.appointmentservice.exception.ForbiddenException;
import kz.samat.smarthealth.appointmentservice.exception.TimeConflictException;
import kz.samat.smarthealth.appointmentservice.model.dto.AppointmentFilter;
import kz.samat.smarthealth.appointmentservice.model.dto.AppointmentHistoryResponse;
import kz.samat.smarthealth.appointmentservice.model.dto.AppointmentPageResponse;
import kz.samat.smarthealth.appointmentservice.model.dto.AppointmentResponse;
import kz.samat.smarthealth.appointmentservice.model.dto.CreateAppointmentRequest;
import kz.samat.smarthealth.appointmentservice.model.dto.CurrentUser;
import kz.samat.smarthealth.appointmentservice.model.dto.DoctorDto;
import kz.samat.smarthealth.appointmentservice.model.dto.Schedule;
import kz.samat.smarthealth.appointmentservice.model.dto.UpdateAppointmentRequest;
import kz.samat.smarthealth.appointmentservice.model.dto.UserDto;
import kz.samat.smarthealth.appointmentservice.model.entity.Appointment;
import kz.samat.smarthealth.appointmentservice.model.entity.AppointmentAction;
import kz.samat.smarthealth.appointmentservice.model.entity.AppointmentHistory;
import kz.samat.smarthealth.appointmentservice.model.entity.AppointmentStatus;
import kz.samat.smarthealth.appointmentservice.repository.AppointmentHistoryRepository;
import kz.samat.smarthealth.appointmentservice.repository.AppointmentRepository;
import kz.samat.smarthealth.appointmentservice.util.CursorUtils;
import kz.samat.smarthealth.appointmentservice.util.CursorUtils.Cursor;
import kz.samat.smarthealth.appointmentservice.util.SlotUtils;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import static kz.samat.smarthealth.appointmentservice.repository.AppointmentSpecifications.after;
import static kz.samat.smarthealth.appointmentservice.repository.AppointmentSpecifications.hasClient;
import static kz.samat.smarthealth.appointmentservice.repository.AppointmentSpecifications.hasParticipant;
import static kz.samat.smarthealth.appointmentservice.repository.AppointmentSpecifications.hasSpecialization;
import static kz.samat.smarthealth.appointmentservice.repository.AppointmentSpecifications.hasStatus;
import static kz.samat.smarthealth.appointmentservice.repository.AppointmentSpecifications.startsAtOrAfter;
import static kz.samat.smarthealth.appointmentservice.repository.AppointmentSpecifications.startsBefore;

@Service
@RequiredArgsConstructor
public class AppointmentService {

    /** The properties the list can be sorted by, and how to read them for a cursor. */
    private static final Map<String, Function<Appointment, Instant>> SORT_PROPERTIES = Map.of(
            "createdAt", Appointment::getCreatedAt,
            "startTime", Appointment::getStartTime);

    private static final String MINOR_CANNOT_BOOK =
            "Patients under 18 cannot book or reschedule appointments; ask your guardian to do it";

    private final AppointmentRepository appointmentRepository;
    private final AppointmentHistoryRepository historyRepository;
    private final DoctorClient doctorClient;
    private final ClinicClient clinicClient;
    private final UserClient userClient;
    private final AppointmentProperties properties;
    private final ModelMapper modelMapper;
    private final AppointmentNames names;

    /**
     * Books one of the doctor's free slots for the caller, or for a dependent of theirs. Only patients book:
     * doctors and administrators are not patients, and patients under 18 leave it to a guardian.
     */
    @Transactional
    public AppointmentResponse createAppointment(CurrentUser currentUser, CreateAppointmentRequest request) {
        if (!currentUser.isPatient()) {
            throw new ForbiddenException(currentUser.isAdmin()
                    ? "Administrators cannot book appointments"
                    : "Only patients can book appointments");
        }
        UUID clientId = request.getPatientId() == null ? currentUser.id() : request.getPatientId();
        if (request.getDoctorId().equals(clientId)) {
            throw new BadRequestException("You cannot book an appointment with yourself");
        }
        DoctorDto doctor = doctorClient.getDoctor(request.getDoctorId());
        UserDto client = userClient.getUser(clientId);
        if (!clientId.equals(currentUser.id())) {
            checkGuardian(currentUser.id(), clientId);
        } else if (client.minor()) {
            throw new ForbiddenException(MINOR_CANNOT_BOOK);
        }
        if (doctor.specialization(request.getSpecializationId()).isEmpty()) {
            throw new BadRequestException("The doctor does not offer specialization " + request.getSpecializationId());
        }
        Schedule schedule = schedule(doctor, request.getClinicId());
        Instant endTime = checkSlot(schedule, request.getStartTime());
        checkTimeIsFree(doctor.userId(), clientId, request.getStartTime(), endTime, null);

        Appointment appointment = modelMapper.map(request, Appointment.class);
        appointment.setEndTime(endTime);
        appointment.setClientId(clientId);
        appointment.setClinicId(schedule.clinicId());
        appointment.setStatus(AppointmentStatus.BOOKED);
        // Flushing sets createdAt and updatedAt before the response is built.
        Appointment saved = appointmentRepository.saveAndFlush(appointment);
        recordChange(saved, AppointmentAction.CREATED, currentUser.id());
        return toResponse(saved);
    }

    /**
     * One page of the user's appointments, as patient and as doctor, or only those of one patient: the user or
     * a dependent of theirs. Pages are cut with a cursor rather than an offset, so appointments booked meanwhile
     * do not shift the pages or repeat items.
     */
    @Transactional(readOnly = true)
    public AppointmentPageResponse getAppointments(UUID userId, AppointmentFilter filter) {
        String[] sortParts = filter.getSort().split(",");
        String property = sortParts[0];
        Sort.Direction direction = Sort.Direction.fromString(sortParts[1]);

        List<Specification<Appointment>> conditions = new ArrayList<>();
        UUID patientId = filter.getPatientId();
        if (patientId == null) {
            conditions.add(hasParticipant(userId));
        } else {
            if (!patientId.equals(userId)) {
                checkGuardian(userId, patientId);
            }
            conditions.add(hasClient(patientId));
        }
        if (StringUtils.hasText(filter.getSpecialization())) {
            // sh-doctor-service owns the specializations' names, so the text is matched there first.
            Set<Integer> specializationIds = names.specializationIdsContaining(filter.getSpecialization().trim());
            if (specializationIds.isEmpty()) {
                return new AppointmentPageResponse(List.of(), null);
            }
            conditions.add(hasSpecialization(specializationIds));
        }
        if (filter.getStatus() != null) {
            conditions.add(hasStatus(filter.getStatus()));
        }
        if (filter.getFrom() != null) {
            conditions.add(startsAtOrAfter(filter.getFrom()));
        }
        if (filter.getTo() != null) {
            conditions.add(startsBefore(filter.getTo()));
        }
        if (filter.getCursor() != null) {
            Cursor cursor = CursorUtils.decode(filter.getCursor());
            if (!cursor.sort().equals(filter.getSort())) {
                throw new BadRequestException("The cursor belongs to another sort order");
            }
            conditions.add(after(property, direction, cursor.value(), cursor.id()));
        }

        // The id breaks ties, so every appointment has one place in the order and the cursor can point past it.
        Sort sort = Sort.by(direction, property, "id");
        // One more than a page tells whether there is a next page.
        List<Appointment> found = appointmentRepository.findBy(Specification.allOf(conditions),
                query -> query.sortBy(sort).limit(filter.getSize() + 1).all());
        boolean hasNextPage = found.size() > filter.getSize();
        List<Appointment> page = hasNextPage ? found.subList(0, filter.getSize()) : found;

        String nextCursor = null;
        if (hasNextPage) {
            Appointment last = page.getLast();
            nextCursor = CursorUtils.encode(
                    new Cursor(filter.getSort(), SORT_PROPERTIES.get(property).apply(last), last.getId()));
        }
        return new AppointmentPageResponse(toResponses(page), nextCursor);
    }

    @Transactional(readOnly = true)
    public AppointmentResponse getAppointment(UUID id, CurrentUser currentUser) {
        return toResponse(findManagedAppointment(id, currentUser));
    }

    /** Every change to the appointment, oldest first, for whoever may see the appointment. */
    @Transactional(readOnly = true)
    public List<AppointmentHistoryResponse> getHistory(UUID id, CurrentUser currentUser) {
        findManagedAppointment(id, currentUser);
        return historyRepository.findByAppointmentIdOrderByIdAsc(id).stream()
                .map(change -> modelMapper.map(change, AppointmentHistoryResponse.class))
                .toList();
    }

    /**
     * Moves the appointment to another free slot of the same doctor. Its patient, its patient's guardians, its
     * doctor or an administrator may do this; a patient under 18 can only cancel.
     */
    @Transactional
    public AppointmentResponse updateAppointment(UUID id, CurrentUser currentUser, UpdateAppointmentRequest request) {
        Appointment appointment = findManagedAppointment(id, currentUser);
        checkActive(appointment);
        checkNotStarted(appointment);
        if (appointment.getClientId().equals(currentUser.id()) && userClient.getUser(currentUser.id()).minor()) {
            throw new ForbiddenException(MINOR_CANNOT_BOOK);
        }
        DoctorDto doctor = doctorClient.getDoctor(appointment.getDoctorId());
        Instant endTime = checkSlot(schedule(doctor, appointment.getClinicId()), request.getStartTime());
        checkTimeIsFree(appointment.getDoctorId(), appointment.getClientId(), request.getStartTime(), endTime,
                appointment.getId());

        appointment.setStartTime(request.getStartTime());
        appointment.setEndTime(endTime);
        appointment.setNotes(request.getNotes());
        // Flushing sets updatedAt before the response is built.
        Appointment saved = appointmentRepository.saveAndFlush(appointment);
        recordChange(saved, AppointmentAction.RESCHEDULED, currentUser.id());
        return toResponse(saved);
    }

    /**
     * Cancels the appointment, which frees its slot; the appointment stays, with its history. Its patient, its
     * patient's guardians, its doctor or an administrator may do this. When the doctor cancels, it is
     * CANCELLED_BY_DOCTOR; anyone else cancels for the patient, so it is CANCELLED_BY_PATIENT. The history keeps
     * who it was.
     */
    @Transactional
    public void cancelAppointment(UUID id, CurrentUser currentUser) {
        Appointment appointment = findManagedAppointment(id, currentUser);
        checkActive(appointment);
        checkNotStarted(appointment);
        appointment.setStatus(appointment.getDoctorId().equals(currentUser.id())
                ? AppointmentStatus.CANCELLED_BY_DOCTOR
                : AppointmentStatus.CANCELLED_BY_PATIENT);
        recordChange(appointmentRepository.saveAndFlush(appointment), AppointmentAction.CANCELLED, currentUser.id());
    }

    /** Cancelled and completed appointments can no longer be moved or cancelled. */
    private void checkActive(Appointment appointment) {
        if (!appointment.getStatus().isActive()) {
            throw new BadRequestException("This appointment is " + appointment.getStatus()
                    + " and can no longer be changed");
        }
    }

    private void recordChange(Appointment appointment, AppointmentAction action, UUID changedBy) {
        historyRepository.save(AppointmentHistory.of(appointment, action, changedBy));
    }

    /**
     * A visit that has started is part of the patient's medical history, which sh-medical-record-service keeps
     * by appointment id, so it can no longer be moved or cancelled.
     */
    private void checkNotStarted(Appointment appointment) {
        if (!appointment.getStartTime().isAfter(Instant.now())) {
            throw new BadRequestException("This visit has already started and can no longer be changed");
        }
    }

    /** Where the doctor sees patients: their own practice, or an active clinic they work at. */
    private Schedule schedule(DoctorDto doctor, UUID clinicId) {
        return clinicId == null ? doctor.schedule() : clinicClient.getSchedule(clinicId, doctor.userId());
    }

    /** Returns when an appointment starting at the time would end, if the time is one of the schedule's slots. */
    private Instant checkSlot(Schedule schedule, Instant startTime) {
        if (!startTime.isAfter(Instant.now())) {
            throw new BadRequestException("The appointment must start in the future");
        }
        if (!SlotUtils.isSlotStart(schedule, startTime, properties.slotDuration())) {
            throw new BadRequestException("The doctor has no slot starting at " + startTime);
        }
        return startTime.plus(properties.slotDuration());
    }

    /** Neither the doctor nor the patient may have another appointment then, in either role. */
    private void checkTimeIsFree(UUID doctorId, UUID clientId, Instant start, Instant end, UUID ignoredAppointmentId) {
        List<Appointment> overlapping = appointmentRepository.findOverlapping(List.of(doctorId, clientId), start, end)
                .stream()
                .filter(appointment -> !appointment.getId().equals(ignoredAppointmentId))
                .toList();
        if (overlapping.stream().anyMatch(appointment -> appointment.hasParticipant(doctorId))) {
            throw new TimeConflictException("This slot is already taken");
        }
        if (!overlapping.isEmpty()) {
            throw new TimeConflictException("The patient already has an appointment at this time");
        }
    }

    /**
     * An appointment's patient and doctor see and change it, and so do the patient's guardians and
     * administrators, who manage every one.
     */
    private Appointment findManagedAppointment(UUID id, CurrentUser currentUser) {
        Appointment appointment = appointmentRepository.findById(id)
                .orElseThrow(() -> new AppointmentNotFoundException(id));
        if (!appointment.hasParticipant(currentUser.id()) && !currentUser.isAdmin()
                && !userClient.isGuardian(currentUser.id(), appointment.getClientId())) {
            throw new ForbiddenException("You can only access your own appointments");
        }
        return appointment;
    }

    /** Guardians act for their dependents: they book for them and see their appointments. */
    private void checkGuardian(UUID userId, UUID dependentId) {
        if (!userClient.isGuardian(userId, dependentId)) {
            throw new ForbiddenException("You can only act for your own dependents");
        }
    }

    private AppointmentResponse toResponse(Appointment appointment) {
        return toResponses(List.of(appointment)).getFirst();
    }

    /** The appointments with the names of their doctors, patients, specializations and clinics. */
    private List<AppointmentResponse> toResponses(List<Appointment> appointments) {
        return names.fill(appointments.stream()
                .map(appointment -> modelMapper.map(appointment, AppointmentResponse.class))
                .toList());
    }
}
