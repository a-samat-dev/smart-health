package kz.samat.smarthealth.clinicservice.controller;

import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import kz.samat.smarthealth.clinicservice.ServicesStub;
import kz.samat.smarthealth.clinicservice.TestcontainersConfig;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static kz.samat.smarthealth.clinicservice.controller.ClinicController.USER_ID_HEADER;
import static kz.samat.smarthealth.clinicservice.controller.ClinicController.USER_ROLES_HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class ClinicControllerTest {

    private static final ServicesStub services = ServicesStub.start();

    private final UUID owner = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        registry.add("services.user-service", services::uri);
        registry.add("services.doctor-service", services::uri);
        registry.add("services.notification-service", services::uri);
    }

    @AfterAll
    static void stopStub() {
        services.stop();
    }

    @AfterEach
    void resetStub() {
        services.setFailingUsers(false);
    }

    private static String clinicJson(String name) {
        return """
                {
                  "name": "%s",
                  "description": "Family medicine and diagnostics.",
                  "address": {"country": "Kazakhstan", "city": "Almaty", "street": "Abay Avenue", "houseNumber": "10"},
                  "contactEmail": "info@sunrise.example",
                  "contactPhone": "+7 727 000 00 00",
                  "website": "https://sunrise.example",
                  "timeZone": "Asia/Almaty"
                }
                """.formatted(name);
    }

    private ResultActions create(UUID userId, String json) throws Exception {
        return mvc.perform(post("/api/v1/clinics").header(USER_ID_HEADER, userId).contentType(APPLICATION_JSON).content(json));
    }

    /** A clinic created by owner, waiting for approval. */
    private String pendingClinic(String name) throws Exception {
        return JsonPath.read(create(owner, clinicJson(name)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    /** A clinic created by owner and approved. */
    private String activeClinic(String name) throws Exception {
        String id = pendingClinic(name);
        setStatus(id, "ACTIVE").andExpect(status().isOk());
        return id;
    }

    private ResultActions setStatus(String clinicId, String status) throws Exception {
        return mvc.perform(put("/api/v1/clinics/{id}/status", clinicId)
                .header(USER_ID_HEADER, UUID.randomUUID()).header(USER_ROLES_HEADER, "ADMIN")
                .contentType(APPLICATION_JSON).content("{\"status\": \"%s\"}".formatted(status)));
    }

    private ResultActions request(UUID userId, String clinicId, UUID doctorId) throws Exception {
        return mvc.perform(post("/api/v1/membership-requests").header(USER_ID_HEADER, userId).contentType(APPLICATION_JSON)
                .content("""
                        {"clinicId": "%s", "doctorId": "%s", "message": "We would love to have you."}
                        """.formatted(clinicId, doctorId)));
    }

    private String requestId(UUID userId, String clinicId, UUID doctorId) throws Exception {
        return JsonPath.read(request(userId, clinicId, doctorId).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    private ResultActions decide(UUID userId, String requestId, String status) throws Exception {
        return mvc.perform(put("/api/v1/membership-requests/{id}", requestId).header(USER_ID_HEADER, userId)
                .contentType(APPLICATION_JSON).content("{\"status\": \"%s\"}".formatted(status)));
    }

    /** A doctor working at the clinic, invited by owner. */
    private UUID memberOf(String clinicId) throws Exception {
        UUID doctorId = services.addDoctor("Aigerim", "Nurlanova");
        decide(doctorId, requestId(owner, clinicId, doctorId), "ACCEPTED").andExpect(status().isOk());
        return doctorId;
    }

    @Nested
    class Clinics {

        @Test
        void aNewClinicWaitsForApprovalAndItsCreatorManagesIt() throws Exception {
            create(owner, clinicJson("Sunrise Clinic"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.status").value("PENDING"))
                    .andExpect(jsonPath("$.adminIds", contains(owner.toString())))
                    .andExpect(jsonPath("$.address.city").value("Almaty"))
                    .andExpect(jsonPath("$.doctorCount").value(0));

            assertThat(services.roleRequests()).anyMatch(call ->
                    call.startsWith("/internal/v1/users/" + owner + "/roles") && call.contains("CLINIC_ADMIN"));
        }

        @Test
        void rollsTheClinicBackWhenItsCreatorCannotBeMadeAClinicAdmin() throws Exception {
            services.setFailingUsers(true);
            UUID creator = UUID.randomUUID();

            create(creator, clinicJson("Doomed Clinic")).andExpect(status().isServiceUnavailable());

            mvc.perform(get("/api/v1/clinics").param("managed", "true").header(USER_ID_HEADER, creator))
                    .andExpect(jsonPath("$.items", empty()));
        }

        @Test
        void patientsUnder18CannotCreateClinics() throws Exception {
            UUID minor = UUID.randomUUID();
            services.refuseRoles(minor);

            create(minor, clinicJson("Teen Clinic"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Patients under 18 and dependents cannot create clinics"));
            mvc.perform(get("/api/v1/clinics").param("managed", "true").header(USER_ID_HEADER, minor))
                    .andExpect(jsonPath("$.items", empty()));
        }

        @Test
        void rejectsAnInvalidClinic() throws Exception {
            create(owner, clinicJson("").replace("Asia/Almaty", "Mars/Olympus").replace("https://", "ftp://"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.details", hasSize(2)));
            create(owner, clinicJson("Clinic").replace("Asia/Almaty", "Mars/Olympus"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Unknown time zone Mars/Olympus"));
        }

        @Test
        void aPendingClinicIsHiddenFromEveryoneButItsAdminsAndAdministrators() throws Exception {
            String id = pendingClinic("Hidden Clinic");

            mvc.perform(get("/api/v1/clinics/{id}", id).header(USER_ID_HEADER, UUID.randomUUID()))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/v1/clinics").param("size", "100").header(USER_ID_HEADER, UUID.randomUUID()))
                    .andExpect(jsonPath("$.items[*].id", not(hasItem(id))));
            mvc.perform(get("/api/v1/clinics/{id}", id).header(USER_ID_HEADER, owner)).andExpect(status().isOk());
            mvc.perform(get("/api/v1/clinics").param("managed", "true").header(USER_ID_HEADER, owner))
                    .andExpect(jsonPath("$.items[*].id", hasItem(id)));
            mvc.perform(get("/api/v1/clinics").param("status", "PENDING").param("size", "100")
                            .header(USER_ID_HEADER, UUID.randomUUID()).header(USER_ROLES_HEADER, "ADMIN"))
                    .andExpect(jsonPath("$.items[*].id", hasItem(id)));
        }

        @Test
        void administratorsApproveAndDeactivateClinicsAndItsAdminsAreTold() throws Exception {
            String id = pendingClinic("Approved Clinic");

            setStatus(id, "ACTIVE").andExpect(jsonPath("$.status").value("ACTIVE"));
            mvc.perform(get("/api/v1/clinics").param("name", "approved clin").param("size", "100")
                            .header(USER_ID_HEADER, UUID.randomUUID()))
                    .andExpect(jsonPath("$.items[*].id", hasItem(id)));

            setStatus(id, "INACTIVE").andExpect(jsonPath("$.status").value("INACTIVE"));
            mvc.perform(get("/api/v1/clinics/{id}", id).header(USER_ID_HEADER, UUID.randomUUID()))
                    .andExpect(status().isNotFound());

            assertThat(services.notifications())
                    .anyMatch(body -> body.contains(owner.toString()) && body.contains("CLINIC_APPROVED"))
                    .anyMatch(body -> body.contains(owner.toString()) && body.contains("CLINIC_DEACTIVATED"));
            mvc.perform(put("/api/v1/clinics/{id}/status", id).header(USER_ID_HEADER, owner)
                            .contentType(APPLICATION_JSON).content("{\"status\": \"ACTIVE\"}"))
                    .andExpect(status().isForbidden());
        }

        @Test
        void rejectingANewClinicHidesItAndTellsItsAdmins() throws Exception {
            String id = pendingClinic("Rejected Clinic");

            setStatus(id, "INACTIVE").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("INACTIVE"));

            mvc.perform(get("/api/v1/clinics/{id}", id).header(USER_ID_HEADER, UUID.randomUUID()))
                    .andExpect(status().isNotFound());
            assertThat(services.notifications())
                    .anyMatch(body -> body.contains(owner.toString()) && body.contains("CLINIC_REJECTED")
                            && body.contains("Rejected Clinic was not approved"));
        }

        @Test
        void administratorsCannotCreateClinics() throws Exception {
            UUID admin = UUID.randomUUID();

            mvc.perform(post("/api/v1/clinics").header(USER_ID_HEADER, admin).header(USER_ROLES_HEADER, "ADMIN")
                            .contentType(APPLICATION_JSON).content(clinicJson("Admin Clinic")))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Administrators cannot create clinics"));

            mvc.perform(get("/api/v1/clinics").param("managed", "true").header(USER_ID_HEADER, admin))
                    .andExpect(jsonPath("$.items", empty()));
            assertThat(services.roleRequests()).noneMatch(call -> call.contains(admin.toString()));
        }

        @Test
        void onlyItsAdminsUpdateAClinic() throws Exception {
            String id = activeClinic("Old Name");

            mvc.perform(put("/api/v1/clinics/{id}", id).header(USER_ID_HEADER, owner)
                            .contentType(APPLICATION_JSON).content(clinicJson("New Name")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("New Name"));
            mvc.perform(put("/api/v1/clinics/{id}", id).header(USER_ID_HEADER, UUID.randomUUID())
                            .contentType(APPLICATION_JSON).content(clinicJson("Stolen")))
                    .andExpect(status().isForbidden());
        }

        @Test
        void aClinicAdminCannotManageAnotherClinic() throws Exception {
            String id = activeClinic("Their Clinic");
            UUID otherClinicAdmin = UUID.randomUUID();
            create(otherClinicAdmin, clinicJson("My Clinic")).andExpect(status().isCreated());

            mvc.perform(put("/api/v1/clinics/{id}", id).header(USER_ID_HEADER, otherClinicAdmin)
                            .header(USER_ROLES_HEADER, "PATIENT,CLINIC_ADMIN")
                            .contentType(APPLICATION_JSON).content(clinicJson("Taken Over")))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Only the clinic's admins can do this"));
            mvc.perform(get("/api/v1/membership-requests").param("clinicId", id)
                            .header(USER_ID_HEADER, otherClinicAdmin).header(USER_ROLES_HEADER, "PATIENT,CLINIC_ADMIN"))
                    .andExpect(status().isForbidden());
        }

        @Test
        void anAdministratorManagesEveryClinic() throws Exception {
            String id = pendingClinic("Waiting Clinic");

            mvc.perform(put("/api/v1/clinics/{id}", id).header(USER_ID_HEADER, UUID.randomUUID())
                            .header(USER_ROLES_HEADER, "ADMIN")
                            .contentType(APPLICATION_JSON).content(clinicJson("Corrected Name")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Corrected Name"))
                    .andExpect(jsonPath("$.adminIds", contains(owner.toString())));
        }
    }

    @Nested
    class Requests {

        @Test
        void aClinicInvitesADoctorWhoAcceptsWithTheirUsualHours() throws Exception {
            String clinicId = activeClinic("Inviting Clinic");
            UUID doctorId = services.addDoctor("Aigerim", "Nurlanova");

            request(owner, clinicId, doctorId)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.direction").value("INVITATION"))
                    .andExpect(jsonPath("$.status").value("PENDING"))
                    .andExpect(jsonPath("$.doctorName").value("Aigerim Nurlanova"))
                    .andExpect(jsonPath("$.clinicName").value("Inviting Clinic"));
            String id = JsonPath.read(mvc.perform(get("/api/v1/membership-requests").param("doctorId", doctorId.toString())
                            .header(USER_ID_HEADER, doctorId))
                    .andExpect(jsonPath("$.items", hasSize(1)))
                    .andExpect(jsonPath("$.items[0].doctorName").value("Aigerim Nurlanova"))
                    .andReturn().getResponse().getContentAsString(), "$.items[0].id");

            decide(doctorId, id, "ACCEPTED").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACCEPTED"));

            mvc.perform(get("/api/v1/clinics/{id}/doctors", clinicId).header(USER_ID_HEADER, UUID.randomUUID()))
                    .andExpect(jsonPath("$[0].doctorName").value("Aigerim Nurlanova"))
                    .andExpect(jsonPath("$[0].specializations").value("Cardiologist, Dermatologist"))
                    .andExpect(jsonPath("$[0].workingHours.start").value("09:00"))
                    .andExpect(jsonPath("$[0].daysOff", contains("SATURDAY", "SUNDAY")))
                    .andExpect(jsonPath("$[0].timeZone").value("Asia/Almaty"));
            assertThat(services.notifications())
                    .anyMatch(body -> body.contains(doctorId.toString()) && body.contains("CLINIC_INVITATION"))
                    .anyMatch(body -> body.contains(owner.toString()) && body.contains("CLINIC_REQUEST_ACCEPTED"));
        }

        @Test
        void aDoctorAsksToJoinAndTheClinicDeclines() throws Exception {
            String clinicId = activeClinic("Choosy Clinic");
            UUID doctorId = services.addDoctor("Dana", "Omarova");

            String id = JsonPath.read(request(doctorId, clinicId, doctorId)
                    .andExpect(jsonPath("$.direction").value("APPLICATION"))
                    .andReturn().getResponse().getContentAsString(), "$.id");
            // The doctor asked, so only the clinic answers; the doctor can only cancel.
            decide(doctorId, id, "ACCEPTED").andExpect(status().isForbidden());
            decide(owner, id, "DECLINED").andExpect(status().isOk());
            decide(owner, id, "ACCEPTED").andExpect(status().isConflict());

            mvc.perform(get("/api/v1/clinics/{id}/doctors", clinicId).header(USER_ID_HEADER, owner))
                    .andExpect(jsonPath("$", empty()));
            assertThat(services.notifications())
                    .anyMatch(body -> body.contains(owner.toString()) && body.contains("CLINIC_APPLICATION"))
                    .anyMatch(body -> body.contains(doctorId.toString()) && body.contains("CLINIC_REQUEST_DECLINED"));
        }

        @Test
        void theSideThatAskedCanCancel() throws Exception {
            String clinicId = activeClinic("Hesitant Clinic");
            UUID doctorId = services.addDoctor("Dana", "Omarova");
            String id = requestId(owner, clinicId, doctorId);

            decide(doctorId, id, "CANCELLED").andExpect(status().isForbidden());
            decide(owner, id, "CANCELLED").andExpect(status().isOk());
            decide(UUID.randomUUID(), id, "CANCELLED").andExpect(status().isNotFound());
        }

        @Test
        void allowsOnePendingRequestAndNoneForADoctorWhoWorksThere() throws Exception {
            String clinicId = activeClinic("Busy Clinic");
            UUID doctorId = services.addDoctor("Dana", "Omarova");
            requestId(owner, clinicId, doctorId);

            request(doctorId, clinicId, doctorId).andExpect(status().isConflict());

            UUID member = memberOf(clinicId);
            request(owner, clinicId, member)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("Dr. Aigerim Nurlanova already works at Busy Clinic"));
        }

        @Test
        void needsAnActiveClinicAndAnActiveDoctor() throws Exception {
            String pending = pendingClinic("Unapproved Clinic");
            UUID doctorId = services.addDoctor("Dana", "Omarova");

            request(owner, pending, doctorId).andExpect(status().isBadRequest());
            request(owner, activeClinic("Real Clinic"), UUID.randomUUID()).andExpect(status().isNotFound());
        }

        @Test
        void onlyTheClinicsAdminsInviteAndOnlyTheDoctorApplies() throws Exception {
            String clinicId = activeClinic("Guarded Clinic");
            UUID doctorId = services.addDoctor("Dana", "Omarova");

            request(UUID.randomUUID(), clinicId, doctorId).andExpect(status().isForbidden());
            mvc.perform(get("/api/v1/membership-requests").param("clinicId", clinicId).header(USER_ID_HEADER, doctorId))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/v1/membership-requests").param("doctorId", doctorId.toString()).header(USER_ID_HEADER, owner))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/v1/membership-requests").header(USER_ID_HEADER, owner))
                    .andExpect(status().isBadRequest());
        }
    }

    @Nested
    class Administrators {

        private final UUID admin = UUID.randomUUID();

        @Test
        void inviteDoctorsAndAnswerApplicationsForAnyClinic() throws Exception {
            String clinicId = activeClinic("Managed Clinic");
            UUID invited = services.addDoctor("Aigerim", "Nurlanova");
            UUID applicant = services.addDoctor("Dana", "Omarova");

            mvc.perform(post("/api/v1/membership-requests").header(USER_ID_HEADER, admin).header(USER_ROLES_HEADER, "ADMIN")
                            .contentType(APPLICATION_JSON).content("""
                                    {"clinicId": "%s", "doctorId": "%s"}
                                    """.formatted(clinicId, invited)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.direction").value("INVITATION"));
            String application = requestId(applicant, clinicId, applicant);

            mvc.perform(get("/api/v1/membership-requests").param("clinicId", clinicId)
                            .header(USER_ID_HEADER, admin).header(USER_ROLES_HEADER, "ADMIN"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items", hasSize(2)));
            mvc.perform(get("/api/v1/membership-requests").param("doctorId", applicant.toString())
                            .header(USER_ID_HEADER, admin).header(USER_ROLES_HEADER, "ADMIN"))
                    .andExpect(jsonPath("$.items", hasSize(1)));
            mvc.perform(put("/api/v1/membership-requests/{id}", application).header(USER_ID_HEADER, admin)
                            .header(USER_ROLES_HEADER, "ADMIN")
                            .contentType(APPLICATION_JSON).content("{\"status\": \"ACCEPTED\"}"))
                    .andExpect(status().isOk());

            mvc.perform(get("/api/v1/clinics/{id}/doctors", clinicId).header(USER_ID_HEADER, owner))
                    .andExpect(jsonPath("$[*].doctorId", contains(applicant.toString())));
        }

        @Test
        void setTheHoursOfAndRemoveAnyClinicsDoctors() throws Exception {
            String clinicId = activeClinic("Overseen Clinic");
            UUID doctorId = memberOf(clinicId);

            mvc.perform(put("/api/v1/clinics/{c}/doctors/{d}", clinicId, doctorId)
                            .header(USER_ID_HEADER, admin).header(USER_ROLES_HEADER, "ADMIN")
                            .contentType(APPLICATION_JSON).content("""
                                    {"workingHours": {"start": "08:00", "end": "12:00"}, "daysOff": []}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.workingHours.start").value("08:00"));
            mvc.perform(delete("/api/v1/clinics/{c}/doctors/{d}", clinicId, doctorId)
                            .header(USER_ID_HEADER, admin).header(USER_ROLES_HEADER, "ADMIN"))
                    .andExpect(status().isNoContent());

            assertThat(services.notifications())
                    .anyMatch(body -> body.contains(doctorId.toString()) && body.contains("CLINIC_DOCTOR_REMOVED"));
        }
    }

    @Nested
    class Doctors {

        @Test
        void eitherSideSetsTheHoursAndTheOtherIsTold() throws Exception {
            String clinicId = activeClinic("Hours Clinic");
            UUID doctorId = memberOf(clinicId);

            mvc.perform(put("/api/v1/clinics/{c}/doctors/{d}", clinicId, doctorId).header(USER_ID_HEADER, doctorId)
                            .contentType(APPLICATION_JSON).content("""
                                    {"workingHours": {"start": "14:00", "end": "20:00"}, "daysOff": ["MONDAY"]}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.workingHours.start").value("14:00"))
                    .andExpect(jsonPath("$.daysOff", contains("MONDAY")));
            mvc.perform(put("/api/v1/clinics/{c}/doctors/{d}", clinicId, doctorId).header(USER_ID_HEADER, owner)
                            .contentType(APPLICATION_JSON).content("""
                                    {"workingHours": {"start": "18:00", "end": "08:00"}, "daysOff": []}
                                    """))
                    .andExpect(status().isBadRequest());
            mvc.perform(put("/api/v1/clinics/{c}/doctors/{d}", clinicId, doctorId).header(USER_ID_HEADER, UUID.randomUUID())
                            .contentType(APPLICATION_JSON).content("""
                                    {"workingHours": {"start": "08:00", "end": "12:00"}, "daysOff": []}
                                    """))
                    .andExpect(status().isForbidden());

            assertThat(services.notifications())
                    .anyMatch(body -> body.contains(owner.toString()) && body.contains("CLINIC_HOURS_CHANGED"));
        }

        @Test
        void aDoctorSeesTheirClinicsAndOthersOnlyActiveOnes() throws Exception {
            String clinicId = activeClinic("Doctor's Clinic");
            UUID doctorId = memberOf(clinicId);
            setStatus(clinicId, "INACTIVE");

            mvc.perform(get("/api/v1/doctors/{id}/clinics", doctorId).header(USER_ID_HEADER, doctorId))
                    .andExpect(jsonPath("$[0].clinicName").value("Doctor's Clinic"))
                    .andExpect(jsonPath("$[0].clinicStatus").value("INACTIVE"));
            mvc.perform(get("/api/v1/doctors/{id}/clinics", doctorId).header(USER_ID_HEADER, UUID.randomUUID()))
                    .andExpect(jsonPath("$", empty()));
        }

        @Test
        void aDoctorLeavesAndAnAdminRemovesADoctor() throws Exception {
            String clinicId = activeClinic("Revolving Clinic");
            UUID leaving = memberOf(clinicId);
            UUID removed = memberOf(clinicId);

            mvc.perform(delete("/api/v1/clinics/{c}/doctors/{d}", clinicId, leaving).header(USER_ID_HEADER, removed))
                    .andExpect(status().isForbidden());
            mvc.perform(delete("/api/v1/clinics/{c}/doctors/{d}", clinicId, leaving).header(USER_ID_HEADER, leaving))
                    .andExpect(status().isNoContent());
            mvc.perform(delete("/api/v1/clinics/{c}/doctors/{d}", clinicId, removed).header(USER_ID_HEADER, owner))
                    .andExpect(status().isNoContent());

            mvc.perform(get("/api/v1/clinics/{id}/doctors", clinicId).header(USER_ID_HEADER, owner))
                    .andExpect(jsonPath("$", empty()));
            assertThat(services.notifications())
                    .anyMatch(body -> body.contains(owner.toString()) && body.contains("CLINIC_DOCTOR_LEFT"))
                    .anyMatch(body -> body.contains(removed.toString()) && body.contains("CLINIC_DOCTOR_REMOVED"));
        }

        @Test
        void sharesTheHoursWithTheAppointmentService() throws Exception {
            String clinicId = activeClinic("Bookable Clinic");
            UUID doctorId = memberOf(clinicId);

            mvc.perform(get("/internal/v1/clinics/{c}/doctors/{d}", clinicId, doctorId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.clinicName").value("Bookable Clinic"))
                    .andExpect(jsonPath("$.clinicStatus").value("ACTIVE"))
                    .andExpect(jsonPath("$.workingHours.end").value("17:00"))
                    .andExpect(jsonPath("$.timeZone").value("Asia/Almaty"));
            mvc.perform(get("/internal/v1/clinics/{c}/doctors/{d}", clinicId, UUID.randomUUID()))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/internal/v1/clinics/{c}", clinicId))
                    .andExpect(jsonPath("$.name").value("Bookable Clinic"))
                    .andExpect(jsonPath("$.adminIds", contains(owner.toString())));
        }

        @Test
        void sharesTheNamesOfManyClinicsAtOnce() throws Exception {
            String first = activeClinic("First Lookup Clinic");
            String second = activeClinic("Second Lookup Clinic");

            mvc.perform(get("/internal/v1/clinics").param("ids", first, second, UUID.randomUUID().toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(2)))
                    .andExpect(jsonPath("$[*].name", containsInAnyOrder("First Lookup Clinic", "Second Lookup Clinic")));
        }
    }
}
