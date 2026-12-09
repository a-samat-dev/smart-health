package kz.samat.smarthealth.appointmentservice.controller;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import kz.samat.smarthealth.appointmentservice.ServicesStub;
import kz.samat.smarthealth.appointmentservice.TestcontainersConfig;
import kz.samat.smarthealth.appointmentservice.model.entity.Appointment;
import kz.samat.smarthealth.appointmentservice.repository.AppointmentRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static kz.samat.smarthealth.appointmentservice.TestAppointments.CARDIOLOGIST;
import static kz.samat.smarthealth.appointmentservice.TestAppointments.PEDIATRICIAN;
import static kz.samat.smarthealth.appointmentservice.TestAppointments.at;
import static kz.samat.smarthealth.appointmentservice.TestAppointments.book;
import static kz.samat.smarthealth.appointmentservice.TestAppointments.booked;
import static kz.samat.smarthealth.appointmentservice.TestAppointments.field;
import static kz.samat.smarthealth.appointmentservice.TestAppointments.nextMonday;
import static kz.samat.smarthealth.appointmentservice.controller.AppointmentController.USER_ID_HEADER;
import static kz.samat.smarthealth.appointmentservice.controller.AppointmentController.USER_ROLES_HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class AppointmentControllerTest {

    private static final ServicesStub services = ServicesStub.start();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AppointmentRepository appointmentRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        registry.add("services.user-service", services::uri);
        registry.add("services.doctor-service", services::uri);
        registry.add("services.clinic-service", services::uri);
    }

    @AfterAll
    static void stopStub() {
        services.stop();
    }

    @AfterEach
    void resetStub() {
        services.setFailing(false);
    }

    private UUID newDoctor() {
        return services.addDoctor("Aigerim", "Nurlanova", CARDIOLOGIST, "Cardiologist");
    }

    private UUID newClient() {
        return services.addUser("Dana", "Omarova");
    }

    @Nested
    class Booking {

        @Test
        void booksAFreeSlot() throws Exception {
            UUID doctorId = newDoctor();
            UUID clientId = newClient();
            LocalDate monday = nextMonday();

            book(mvc, clientId, doctorId, CARDIOLOGIST, at(monday, "10:30"))
                    .andExpect(status().isCreated())
                    .andExpect(header().exists("Location"))
                    .andExpect(jsonPath("$.doctorId").value(doctorId.toString()))
                    .andExpect(jsonPath("$.doctorName").value("Aigerim Nurlanova"))
                    .andExpect(jsonPath("$.clientId").value(clientId.toString()))
                    .andExpect(jsonPath("$.clientName").value("Dana Omarova"))
                    .andExpect(jsonPath("$.specializationName").value("Cardiologist"))
                    .andExpect(jsonPath("$.startTime").value(at(monday, "10:30").toString()))
                    .andExpect(jsonPath("$.endTime").value(at(monday, "11:00").toString()))
                    .andExpect(jsonPath("$.notes").value("Headache for a week"))
                    .andExpect(jsonPath("$.status").value("BOOKED"))
                    .andExpect(jsonPath("$.recommendation").doesNotExist())
                    .andExpect(jsonPath("$.createdAt").isNotEmpty());
        }

        @Test
        void rejectsTimesThatAreNotSlots() throws Exception {
            UUID doctorId = newDoctor();
            LocalDate monday = nextMonday();

            book(mvc, newClient(), doctorId, CARDIOLOGIST, at(monday, "09:10"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("The doctor has no slot starting at " + at(monday, "09:10")));
            book(mvc, newClient(), doctorId, CARDIOLOGIST, at(monday, "11:45")).andExpect(status().isBadRequest());
            book(mvc, newClient(), doctorId, CARDIOLOGIST, at(monday, "12:00")).andExpect(status().isBadRequest());
            book(mvc, newClient(), doctorId, CARDIOLOGIST, at(monday.plusDays(5), "09:00")).andExpect(status().isBadRequest());
        }

        @Test
        void rejectsTimesInThePast() throws Exception {
            book(mvc, newClient(), newDoctor(), CARDIOLOGIST, at(nextMonday().minusWeeks(2), "09:00"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("The appointment must start in the future"));
        }

        @Test
        void rejectsASlotThatIsTaken() throws Exception {
            UUID doctorId = newDoctor();
            booked(mvc, newClient(), doctorId, CARDIOLOGIST, at(nextMonday(), "09:00"));

            book(mvc, newClient(), doctorId, CARDIOLOGIST, at(nextMonday(), "09:00"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("This slot is already taken"));
        }

        @Test
        void rejectsAPatientWhoHasAnotherAppointmentThen() throws Exception {
            UUID clientId = newClient();
            booked(mvc, clientId, newDoctor(), CARDIOLOGIST, at(nextMonday(), "09:00"));

            book(mvc, clientId, newDoctor(), CARDIOLOGIST, at(nextMonday(), "09:00"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("The patient already has an appointment at this time"));
        }

        @Test
        void rejectsASpecializationTheDoctorDoesNotOffer() throws Exception {
            book(mvc, newClient(), newDoctor(), PEDIATRICIAN, at(nextMonday(), "09:00"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("The doctor does not offer specialization " + PEDIATRICIAN));
        }

        @Test
        void rejectsAnAppointmentWithYourself() throws Exception {
            UUID doctorId = newDoctor();

            book(mvc, doctorId, doctorId, CARDIOLOGIST, at(nextMonday(), "09:00"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("You cannot book an appointment with yourself"));
        }

        @Test
        void administratorsCannotBook() throws Exception {
            UUID doctorId = newDoctor();
            UUID adminId = newClient();

            mvc.perform(post("/api/v1/appointments").header(USER_ID_HEADER, adminId).header(USER_ROLES_HEADER, "ADMIN")
                            .contentType(APPLICATION_JSON).content("""
                                    {"doctorId": "%s", "specializationId": %d, "startTime": "%s"}
                                    """.formatted(doctorId, CARDIOLOGIST, at(nextMonday(), "09:00"))))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Administrators cannot book appointments"));

            // The slot is still free for patients.
            book(mvc, newClient(), doctorId, CARDIOLOGIST, at(nextMonday(), "09:00")).andExpect(status().isCreated());
        }

        @Test
        void onlyPatientsBook() throws Exception {
            UUID doctorId = newDoctor();
            UUID otherDoctorId = newDoctor();
            String json = """
                    {"doctorId": "%s", "specializationId": %d, "startTime": "%s"}
                    """.formatted(doctorId, CARDIOLOGIST, at(nextMonday(), "09:00"));

            mvc.perform(post("/api/v1/appointments").header(USER_ID_HEADER, newClient()).header(USER_ROLES_HEADER, "CLINIC_ADMIN")
                            .contentType(APPLICATION_JSON).content(json))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Only patients can book appointments"));
            mvc.perform(post("/api/v1/appointments").header(USER_ID_HEADER, newClient())
                            .contentType(APPLICATION_JSON).content(json))
                    .andExpect(status().isForbidden());
            // A doctor is not a patient, so they cannot book, not even with another doctor.
            mvc.perform(post("/api/v1/appointments").header(USER_ID_HEADER, otherDoctorId).header(USER_ROLES_HEADER, "DOCTOR,CLINIC_ADMIN")
                            .contentType(APPLICATION_JSON).content(json))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Only patients can book appointments"));
            mvc.perform(post("/api/v1/appointments").header(USER_ID_HEADER, newClient()).header(USER_ROLES_HEADER, "PATIENT,CLINIC_ADMIN")
                            .contentType(APPLICATION_JSON).content(json))
                    .andExpect(status().isCreated());
        }

        @Test
        void answersServiceUnavailableWhenTheDoctorServiceIsDown() throws Exception {
            UUID doctorId = newDoctor();
            services.setFailing(true);

            book(mvc, newClient(), doctorId, CARDIOLOGIST, at(nextMonday(), "09:00"))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.message").value("Doctor service is unavailable, please try again later"));
        }
    }

    @Nested
    class Listing {

        @Test
        void pagesThroughTheAppointmentsNewestBookingFirst() throws Exception {
            UUID doctorId = newDoctor();
            UUID clientId = newClient();
            List<String> bookedIds = new ArrayList<>();
            for (String time : List.of("09:00", "09:30", "10:00", "10:30", "11:00")) {
                bookedIds.add(booked(mvc, clientId, doctorId, CARDIOLOGIST, at(nextMonday(), time)));
            }

            List<String> listedIds = new ArrayList<>();
            String cursor = null;
            List<Integer> pageSizes = new ArrayList<>();
            do {
                var request = get("/api/v1/appointments").header(USER_ID_HEADER, clientId).param("size", "2");
                if (cursor != null) {
                    request.param("cursor", cursor);
                }
                String page = mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
                List<String> ids = field(page, "items[*].id");
                pageSizes.add(ids.size());
                listedIds.addAll(ids);
                cursor = field(page, "nextCursor");
            } while (cursor != null);

            assertThat(pageSizes).containsExactly(2, 2, 1);
            assertThat(listedIds).containsExactlyElementsOf(bookedIds.reversed());
        }

        @Test
        void sortsByStartTime() throws Exception {
            UUID doctorId = newDoctor();
            UUID clientId = newClient();
            String late = booked(mvc, clientId, doctorId, CARDIOLOGIST, at(nextMonday(), "11:00"));
            String early = booked(mvc, clientId, doctorId, CARDIOLOGIST, at(nextMonday(), "09:00"));

            mvc.perform(get("/api/v1/appointments").header(USER_ID_HEADER, clientId).param("sort", "startTime,asc"))
                    .andExpect(jsonPath("$.items[*].id", contains(early, late)));
            mvc.perform(get("/api/v1/appointments").header(USER_ID_HEADER, clientId).param("sort", "startTime,desc"))
                    .andExpect(jsonPath("$.items[*].id", contains(late, early)));
        }

        @Test
        void searchesBySpecialization() throws Exception {
            UUID clientId = newClient();
            String cardiology = booked(mvc, clientId, newDoctor(), CARDIOLOGIST, at(nextMonday(), "09:00"));
            UUID pediatrician = services.addDoctor("Aliya", "Bekova", PEDIATRICIAN, "Pediatrician");
            booked(mvc, clientId, pediatrician, PEDIATRICIAN, at(nextMonday(), "10:00"));

            mvc.perform(get("/api/v1/appointments").header(USER_ID_HEADER, clientId).param("specialization", "CARDIO"))
                    .andExpect(jsonPath("$.items[*].id", contains(cardiology)));
            mvc.perform(get("/api/v1/appointments").header(USER_ID_HEADER, clientId).param("specialization", "%"))
                    .andExpect(jsonPath("$.items", hasSize(0)));
        }

        @Test
        void filtersByStartTime() throws Exception {
            UUID doctorId = newDoctor();
            UUID clientId = newClient();
            LocalDate monday = nextMonday();
            booked(mvc, clientId, doctorId, CARDIOLOGIST, at(monday, "09:00"));
            String tuesday = booked(mvc, clientId, doctorId, CARDIOLOGIST, at(monday.plusDays(1), "09:00"));
            booked(mvc, clientId, doctorId, CARDIOLOGIST, at(monday.plusDays(2), "09:00"));

            mvc.perform(get("/api/v1/appointments").header(USER_ID_HEADER, clientId)
                            .param("from", at(monday.plusDays(1), "00:00").toString())
                            .param("to", at(monday.plusDays(2), "00:00").toString()))
                    .andExpect(jsonPath("$.items[*].id", contains(tuesday)))
                    .andExpect(jsonPath("$.nextCursor").value(nullValue()));
        }

        @Test
        void showsDoctorsTheAppointmentsBookedWithThem() throws Exception {
            UUID doctorId = newDoctor();
            String appointmentId = booked(mvc, newClient(), doctorId, CARDIOLOGIST, at(nextMonday(), "09:00"));

            mvc.perform(get("/api/v1/appointments").header(USER_ID_HEADER, doctorId))
                    .andExpect(jsonPath("$.items[*].id", contains(appointmentId)))
                    .andExpect(jsonPath("$.items[0].clientName").value("Dana Omarova"));
            mvc.perform(get("/api/v1/appointments").header(USER_ID_HEADER, newClient()))
                    .andExpect(jsonPath("$.items", hasSize(0)));
        }

        @Test
        void rejectsInvalidParameters() throws Exception {
            UUID clientId = newClient();
            UUID doctorId = newDoctor();
            booked(mvc, clientId, doctorId, CARDIOLOGIST, at(nextMonday(), "09:00"));
            booked(mvc, clientId, doctorId, CARDIOLOGIST, at(nextMonday(), "09:30"));
            String cursor = field(mvc.perform(get("/api/v1/appointments").header(USER_ID_HEADER, clientId).param("size", "1"))
                    .andReturn().getResponse().getContentAsString(), "nextCursor");

            mvc.perform(get("/api/v1/appointments").header(USER_ID_HEADER, clientId)
                            .param("sort", "doctorName,asc").param("size", "0").param("from", "yesterday"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.details", contains(
                            "from: invalid value",
                            "size: must be greater than or equal to 1",
                            "sort: must be createdAt or startTime, then asc or desc, such as startTime,asc")));
            mvc.perform(get("/api/v1/appointments").header(USER_ID_HEADER, clientId).param("cursor", "not-a-cursor"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Invalid cursor"));
            mvc.perform(get("/api/v1/appointments").header(USER_ID_HEADER, clientId)
                            .param("cursor", cursor).param("sort", "startTime,asc"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("The cursor belongs to another sort order"));
        }
    }

    /** A doctor sees patients at their own practice and at the clinics they work at, each with its own hours. */
    @Nested
    class AtClinics {

        private ResultActions bookAt(UUID clientId, UUID doctorId, UUID clinicId, Instant startTime) throws Exception {
            return mvc.perform(post("/api/v1/appointments").header(USER_ID_HEADER, clientId).header(USER_ROLES_HEADER, "PATIENT")
                    .contentType(APPLICATION_JSON)
                    .content("""
                            {"doctorId": "%s", "clinicId": "%s", "specializationId": %d, "startTime": "%s"}
                            """.formatted(doctorId, clinicId, CARDIOLOGIST, startTime)));
        }

        @Test
        void listsTheSlotsAtTheClinicFromTheHoursThere() throws Exception {
            UUID doctorId = newDoctor();
            UUID clinicId = services.addClinic(doctorId, "Sunrise Clinic", true);
            LocalDate monday = nextMonday();

            mvc.perform(get("/api/v1/slots").header(USER_ID_HEADER, newClient())
                            .param("doctorId", doctorId.toString()).param("clinicId", clinicId.toString())
                            .param("from", at(monday, "00:00").toString()).param("to", at(monday.plusDays(1), "00:00").toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(8)))
                    .andExpect(jsonPath("$[0].startTime").value(at(monday, "14:00").toString()));
        }

        @Test
        void booksTheDoctorAtTheClinic() throws Exception {
            UUID doctorId = newDoctor();
            UUID clinicId = services.addClinic(doctorId, "Sunrise Clinic", true);

            bookAt(newClient(), doctorId, clinicId, at(nextMonday(), "14:30"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.clinicId").value(clinicId.toString()))
                    .andExpect(jsonPath("$.clinicName").value("Sunrise Clinic"));
            // The doctor's own practice opens at 09:00; the clinic only at 14:00.
            bookAt(newClient(), doctorId, clinicId, at(nextMonday(), "09:00"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void keepsTheDoctorInOnePlaceAtATime() throws Exception {
            UUID doctorId = newDoctor();
            UUID first = services.addClinic(doctorId, "First Clinic", true);
            UUID second = services.addClinic(doctorId, "Second Clinic", true);

            bookAt(newClient(), doctorId, first, at(nextMonday(), "15:00")).andExpect(status().isCreated());
            bookAt(newClient(), doctorId, second, at(nextMonday(), "15:00")).andExpect(status().isConflict());
        }

        @Test
        void refusesAClinicTheDoctorDoesNotWorkAtOrThatIsInactive() throws Exception {
            UUID doctorId = newDoctor();
            UUID inactive = services.addClinic(doctorId, "Closed Clinic", false);

            bookAt(newClient(), doctorId, UUID.randomUUID(), at(nextMonday(), "14:00"))
                    .andExpect(status().isBadRequest());
            bookAt(newClient(), doctorId, inactive, at(nextMonday(), "14:00"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Closed Clinic is not taking appointments"));
        }

        @Test
        void reschedulesWithinTheSameClinic() throws Exception {
            UUID doctorId = newDoctor();
            UUID clinicId = services.addClinic(doctorId, "Sunrise Clinic", true);
            UUID clientId = newClient();
            String id = field(bookAt(clientId, doctorId, clinicId, at(nextMonday(), "14:00"))
                    .andReturn().getResponse().getContentAsString(), "id");

            mvc.perform(put("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, clientId).contentType(APPLICATION_JSON)
                            .content("""
                                    {"startTime": "%s"}
                                    """.formatted(at(nextMonday(), "16:00"))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.clinicName").value("Sunrise Clinic"));
            mvc.perform(put("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, clientId).contentType(APPLICATION_JSON)
                            .content("""
                                    {"startTime": "%s"}
                                    """.formatted(at(nextMonday(), "10:00"))))
                    .andExpect(status().isBadRequest());
        }
    }

    @Nested
    class Dependents {

        private ResultActions bookFor(UUID guardianId, UUID dependentId, UUID doctorId, Instant startTime) throws Exception {
            return mvc.perform(post("/api/v1/appointments").header(USER_ID_HEADER, guardianId).header(USER_ROLES_HEADER, "PATIENT")
                    .contentType(APPLICATION_JSON).content("""
                            {"patientId": "%s", "doctorId": "%s", "specializationId": %d, "startTime": "%s"}
                            """.formatted(dependentId, doctorId, CARDIOLOGIST, startTime)));
        }

        @Test
        void aPatientUnder18CannotBook() throws Exception {
            book(mvc, services.addMinor("Dana", "Omarova"), newDoctor(), CARDIOLOGIST, at(nextMonday(), "09:00"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value(
                            "Patients under 18 cannot book or reschedule appointments; ask your guardian to do it"));
        }

        @Test
        void aGuardianBooksForTheirDependent() throws Exception {
            UUID dependentId = services.addMinor("Dana", "Omarova");
            UUID guardianId = newClient();
            services.setGuardian(dependentId, guardianId);

            bookFor(guardianId, dependentId, newDoctor(), at(nextMonday(), "09:00"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.clientId").value(dependentId.toString()))
                    .andExpect(jsonPath("$.clientName").value("Dana Omarova"));
        }

        @Test
        void onlyAGuardianBooksForSomeoneElse() throws Exception {
            UUID dependentId = services.addMinor("Dana", "Omarova");

            bookFor(newClient(), dependentId, newDoctor(), at(nextMonday(), "09:00"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("You can only act for your own dependents"));
        }

        @Test
        void aGuardianSeesAndManagesTheDependentsAppointments() throws Exception {
            UUID dependentId = services.addMinor("Dana", "Omarova");
            UUID guardianId = newClient();
            services.setGuardian(dependentId, guardianId);
            UUID doctorId = newDoctor();
            String id = field(bookFor(guardianId, dependentId, doctorId, at(nextMonday(), "09:00"))
                    .andReturn().getResponse().getContentAsString(), "id");
            booked(mvc, guardianId, doctorId, CARDIOLOGIST, at(nextMonday(), "10:00"));

            mvc.perform(get("/api/v1/appointments").param("patientId", dependentId.toString()).header(USER_ID_HEADER, guardianId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[*].id", contains(id)));
            mvc.perform(get("/api/v1/appointments").param("patientId", dependentId.toString()).header(USER_ID_HEADER, newClient()))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, guardianId)).andExpect(status().isOk());
            mvc.perform(put("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, guardianId).contentType(APPLICATION_JSON)
                            .content("""
                                    {"startTime": "%s"}
                                    """.formatted(at(nextMonday(), "11:00"))))
                    .andExpect(status().isOk());
            mvc.perform(delete("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, guardianId))
                    .andExpect(status().isNoContent());
        }

        @Test
        void aDependentCancelsButDoesNotReschedule() throws Exception {
            UUID dependentId = services.addMinor("Dana", "Omarova");
            UUID guardianId = newClient();
            services.setGuardian(dependentId, guardianId);
            String id = field(bookFor(guardianId, dependentId, newDoctor(), at(nextMonday(), "09:00"))
                    .andReturn().getResponse().getContentAsString(), "id");

            mvc.perform(put("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, dependentId).contentType(APPLICATION_JSON)
                            .content("""
                                    {"startTime": "%s"}
                                    """.formatted(at(nextMonday(), "11:00"))))
                    .andExpect(status().isForbidden());
            mvc.perform(delete("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, dependentId))
                    .andExpect(status().isNoContent());
        }
    }

    @Nested
    class Managing {

        @Test
        void reschedulesToAnotherFreeSlot() throws Exception {
            UUID clientId = newClient();
            String id = booked(mvc, clientId, newDoctor(), CARDIOLOGIST, at(nextMonday(), "09:00"));

            mvc.perform(put("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, clientId).contentType(APPLICATION_JSON)
                            .content("""
                                    {"startTime": "%s", "notes": "Moved"}
                                    """.formatted(at(nextMonday(), "11:30"))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.startTime").value(at(nextMonday(), "11:30").toString()))
                    .andExpect(jsonPath("$.endTime").value(at(nextMonday(), "12:00").toString()))
                    .andExpect(jsonPath("$.notes").value("Moved"));
        }

        @Test
        void cancelsAndFreesTheSlot() throws Exception {
            UUID doctorId = newDoctor();
            UUID clientId = newClient();
            String id = booked(mvc, clientId, doctorId, CARDIOLOGIST, at(nextMonday(), "09:00"));

            mvc.perform(delete("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, doctorId))
                    .andExpect(status().isNoContent());

            mvc.perform(get("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, clientId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED_BY_DOCTOR"));
            booked(mvc, newClient(), doctorId, CARDIOLOGIST, at(nextMonday(), "09:00"));
        }

        @Test
        void aPatientsCancellationIsCancelledByPatient() throws Exception {
            UUID clientId = newClient();
            String id = booked(mvc, clientId, newDoctor(), CARDIOLOGIST, at(nextMonday(), "09:00"));

            mvc.perform(delete("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, clientId))
                    .andExpect(status().isNoContent());

            mvc.perform(get("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, clientId))
                    .andExpect(jsonPath("$.status").value("CANCELLED_BY_PATIENT"));
        }

        @Test
        void aCancelledAppointmentCannotBeChangedOrCancelledAgain() throws Exception {
            UUID clientId = newClient();
            String id = booked(mvc, clientId, newDoctor(), CARDIOLOGIST, at(nextMonday(), "09:00"));
            mvc.perform(delete("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, clientId))
                    .andExpect(status().isNoContent());

            mvc.perform(put("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, clientId).contentType(APPLICATION_JSON)
                            .content("""
                                    {"startTime": "%s"}
                                    """.formatted(at(nextMonday(), "11:30"))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("This appointment is CANCELLED_BY_PATIENT and can no longer be changed"));
            mvc.perform(delete("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, clientId))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void listsByStatus() throws Exception {
            UUID clientId = newClient();
            UUID doctorId = newDoctor();
            String cancelled = booked(mvc, clientId, doctorId, CARDIOLOGIST, at(nextMonday(), "09:00"));
            String kept = booked(mvc, clientId, doctorId, CARDIOLOGIST, at(nextMonday(), "10:00"));
            mvc.perform(delete("/api/v1/appointments/{id}", cancelled).header(USER_ID_HEADER, clientId))
                    .andExpect(status().isNoContent());

            mvc.perform(get("/api/v1/appointments").param("status", "BOOKED").header(USER_ID_HEADER, clientId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[*].id", contains(kept)))
                    .andExpect(jsonPath("$.items[0].status").value("BOOKED"));
        }

        @Test
        void showsTheNamesFromTheServicesThatOwnThem() throws Exception {
            UUID clientId = newClient();
            UUID doctorId = newDoctor();
            String id = booked(mvc, clientId, doctorId, CARDIOLOGIST, at(nextMonday(), "09:00"));
            services.renameUser(doctorId, "Aigerim", "Sadykova");

            mvc.perform(get("/api/v1/appointments").header(USER_ID_HEADER, clientId))
                    .andExpect(jsonPath("$.items[0].id").value(id))
                    .andExpect(jsonPath("$.items[0].doctorName").value("Aigerim Sadykova"))
                    .andExpect(jsonPath("$.items[0].clientName").value("Dana Omarova"))
                    .andExpect(jsonPath("$.items[0].specializationName").value("Cardiologist"));
        }

        @Test
        void showsAppointmentsWithoutNamesWhileTheOtherServicesAreDown() throws Exception {
            UUID clientId = newClient();
            String id = booked(mvc, clientId, newDoctor(), CARDIOLOGIST, at(nextMonday(), "09:00"));
            services.setFailing(true);
            try {
                mvc.perform(get("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, clientId))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.doctorName").value(nullValue()))
                        .andExpect(jsonPath("$.clientName").value(nullValue()))
                        .andExpect(jsonPath("$.status").value("BOOKED"));
            } finally {
                services.setFailing(false);
            }
        }

        @Test
        void keepsTheHistoryOfEveryChange() throws Exception {
            UUID clientId = newClient();
            UUID doctorId = newDoctor();
            String id = booked(mvc, clientId, doctorId, CARDIOLOGIST, at(nextMonday(), "09:00"));
            mvc.perform(put("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, clientId).contentType(APPLICATION_JSON)
                            .content("""
                                    {"startTime": "%s", "notes": "Moved"}
                                    """.formatted(at(nextMonday(), "11:30"))))
                    .andExpect(status().isOk());
            mvc.perform(delete("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, doctorId))
                    .andExpect(status().isNoContent());

            mvc.perform(get("/api/v1/appointments/{id}/history", id).header(USER_ID_HEADER, clientId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].action", contains("CREATED", "RESCHEDULED", "CANCELLED")))
                    .andExpect(jsonPath("$[*].changedBy",
                            contains(clientId.toString(), clientId.toString(), doctorId.toString())))
                    .andExpect(jsonPath("$[*].status", contains("BOOKED", "BOOKED", "CANCELLED_BY_DOCTOR")))
                    .andExpect(jsonPath("$[*].startTime", contains(at(nextMonday(), "09:00").toString(),
                            at(nextMonday(), "11:30").toString(), at(nextMonday(), "11:30").toString())))
                    .andExpect(jsonPath("$[1].notes").value("Moved"));
            mvc.perform(get("/api/v1/appointments/{id}/history", id).header(USER_ID_HEADER, newClient()))
                    .andExpect(status().isForbidden());
        }

        /** A visit that has started is in the patient's medical history. */
        @Test
        void cannotChangeOrCancelAVisitThatHasStarted() throws Exception {
            UUID clientId = newClient();
            String id = booked(mvc, clientId, newDoctor(), CARDIOLOGIST, at(nextMonday(), "09:00"));
            Appointment appointment = appointmentRepository.findById(UUID.fromString(id)).orElseThrow();
            appointment.setStartTime(Instant.now().minus(Duration.ofMinutes(5)));
            appointmentRepository.save(appointment);

            mvc.perform(put("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, clientId).contentType(APPLICATION_JSON)
                            .content("""
                                    {"startTime": "%s"}
                                    """.formatted(at(nextMonday(), "11:30"))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("This visit has already started and can no longer be changed"));
            mvc.perform(delete("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, clientId))
                    .andExpect(status().isBadRequest());
            mvc.perform(get("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, clientId))
                    .andExpect(status().isOk());
        }

        @Test
        void isOnlyForThePatientAndTheDoctor() throws Exception {
            UUID clientId = newClient();
            String id = booked(mvc, clientId, newDoctor(), CARDIOLOGIST, at(nextMonday(), "09:00"));
            UUID stranger = newClient();

            mvc.perform(get("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, stranger))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("You can only access your own appointments"));
            mvc.perform(delete("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, stranger))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, clientId))
                    .andExpect(status().isOk());
        }

        @Test
        void isManagedByAnAdministrator() throws Exception {
            UUID clientId = newClient();
            String id = booked(mvc, clientId, newDoctor(), CARDIOLOGIST, at(nextMonday(), "09:00"));
            UUID admin = UUID.randomUUID();

            mvc.perform(get("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, admin).header(USER_ROLES_HEADER, "ADMIN"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.clientId").value(clientId.toString()));
            mvc.perform(put("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, admin).header(USER_ROLES_HEADER, "ADMIN")
                            .contentType(APPLICATION_JSON).content("""
                                    {"startTime": "%s"}
                                    """.formatted(at(nextMonday(), "11:30"))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.clientId").value(clientId.toString()));
            mvc.perform(delete("/api/v1/appointments/{id}", id).header(USER_ID_HEADER, admin).header(USER_ROLES_HEADER, "ADMIN"))
                    .andExpect(status().isNoContent());
        }

        @Test
        void rejectsRequestsWithoutTheUserIdHeader() throws Exception {
            mvc.perform(get("/api/v1/appointments"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Missing X-User-Id header"));
        }
    }
}
