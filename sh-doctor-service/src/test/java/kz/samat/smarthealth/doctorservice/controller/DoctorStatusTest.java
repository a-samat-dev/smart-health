package kz.samat.smarthealth.doctorservice.controller;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import kz.samat.smarthealth.doctorservice.TestcontainersConfig;
import kz.samat.smarthealth.doctorservice.UserServiceStub;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static kz.samat.smarthealth.doctorservice.TestDoctors.doctorJson;
import static kz.samat.smarthealth.doctorservice.TestDoctors.field;
import static kz.samat.smarthealth.doctorservice.TestDoctors.pdf;
import static kz.samat.smarthealth.doctorservice.TestDoctors.register;
import static kz.samat.smarthealth.doctorservice.TestDoctors.setStatus;
import static kz.samat.smarthealth.doctorservice.controller.DoctorController.USER_ID_HEADER;
import static kz.samat.smarthealth.doctorservice.controller.DoctorController.USER_ROLES_HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * New doctors wait for an administrator's approval, and administrators can reject or deactivate them. Administrators
 * cannot be doctors themselves.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class DoctorStatusTest {

    private static final UserServiceStub userService = UserServiceStub.start();

    @Autowired
    private MockMvc mvc;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        registry.add("services.user-service", userService::uri);
        registry.add("services.notification-service", userService::uri);
    }

    @AfterAll
    static void stopStub() {
        userService.stop();
    }

    private UUID pendingDoctor() throws Exception {
        UUID userId = userService.addUser("Aigerim", "Nurlanova");
        String doctor = register(mvc, userId, doctorJson(), pdf("license")).andReturn().getResponse().getContentAsString();
        assertThat((String) field(doctor, "status")).isEqualTo("PENDING");
        return userId;
    }

    @Test
    void aNewDoctorIsHiddenFromEveryoneButThemselvesAndAdministrators() throws Exception {
        UUID doctorId = pendingDoctor();

        mvc.perform(get("/api/v1/doctors/{id}", doctorId).header(USER_ID_HEADER, UUID.randomUUID()))
                .andExpect(status().isNotFound());
        // Other services call without the headers, so they cannot book or review a doctor awaiting approval.
        mvc.perform(get("/api/v1/doctors/{id}", doctorId)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/doctors/{id}/license-file", doctorId)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/doctors").param("size", "100"))
                .andExpect(jsonPath("$.items[*].userId", not(hasItem(doctorId.toString()))));

        mvc.perform(get("/api/v1/doctors/{id}", doctorId).header(USER_ID_HEADER, doctorId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
        mvc.perform(get("/api/v1/doctors/{id}/license-file", doctorId)
                        .header(USER_ID_HEADER, UUID.randomUUID()).header(USER_ROLES_HEADER, "CLINIC_ADMIN,ADMIN"))
                .andExpect(status().isOk());
    }

    @Test
    void administratorsListDoctorsAwaitingApproval() throws Exception {
        UUID doctorId = pendingDoctor();

        mvc.perform(get("/api/v1/doctors").param("status", "PENDING").param("size", "100")
                        .header(USER_ID_HEADER, UUID.randomUUID()).header(USER_ROLES_HEADER, "ADMIN"))
                .andExpect(jsonPath("$.items[*].userId", hasItem(doctorId.toString())));
        // Anyone else gets active doctors whatever they ask for.
        mvc.perform(get("/api/v1/doctors").param("status", "PENDING").param("size", "100")
                        .header(USER_ID_HEADER, UUID.randomUUID()).header(USER_ROLES_HEADER, "DOCTOR"))
                .andExpect(jsonPath("$.items[*].userId", not(hasItem(doctorId.toString()))));
    }

    @Test
    void approvingAndDeactivatingShowsAndHidesTheDoctorAndTellsThem() throws Exception {
        UUID doctorId = pendingDoctor();

        setStatus(mvc, doctorId, "ACTIVE").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        mvc.perform(get("/api/v1/doctors/{id}", doctorId)).andExpect(status().isOk());

        setStatus(mvc, doctorId, "INACTIVE").andExpect(jsonPath("$.status").value("INACTIVE"));
        mvc.perform(get("/api/v1/doctors/{id}", doctorId)).andExpect(status().isNotFound());

        assertThat(userService.notifications())
                .anyMatch(body -> body.contains(doctorId.toString()) && body.contains("DOCTOR_APPROVED"))
                .anyMatch(body -> body.contains(doctorId.toString()) && body.contains("DOCTOR_DEACTIVATED"));
    }

    @Test
    void rejectingANewDoctorHidesThemAndTellsThemItWasNotApproved() throws Exception {
        UUID doctorId = pendingDoctor();

        setStatus(mvc, doctorId, "INACTIVE").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("INACTIVE"));

        mvc.perform(get("/api/v1/doctors/{id}", doctorId)).andExpect(status().isNotFound());
        assertThat(userService.notifications())
                .anyMatch(body -> body.contains(doctorId.toString()) && body.contains("DOCTOR_REJECTED"))
                .noneMatch(body -> body.contains(doctorId.toString()) && body.contains("DOCTOR_DEACTIVATED"));
    }

    @Test
    void administratorsCannotRegisterAsDoctors() throws Exception {
        UUID adminId = userService.addUser("Root", "Admin");

        mvc.perform(multipart("/api/v1/doctors")
                        .file(new MockMultipartFile("doctor", "", "application/json", doctorJson().getBytes(StandardCharsets.UTF_8)))
                        .file(new MockMultipartFile("licenseFile", "license.pdf", "application/pdf", pdf("license")))
                        .header(USER_ID_HEADER, adminId)
                        .header(USER_ROLES_HEADER, "ADMIN"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Administrators cannot register as doctors"));

        mvc.perform(get("/api/v1/doctors/{id}", adminId).header(USER_ID_HEADER, adminId)).andExpect(status().isNotFound());
        assertThat(userService.requestsFor(adminId)).isEmpty();
    }

    @Test
    void onlyAdministratorsChangeTheStatus() throws Exception {
        UUID doctorId = pendingDoctor();

        mvc.perform(put("/api/v1/doctors/{id}/status", doctorId).header(USER_ID_HEADER, doctorId)
                        .contentType(APPLICATION_JSON).content("""
                                {"status": "ACTIVE"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Only administrators can approve or deactivate doctors"));
        setStatus(mvc, doctorId, "PENDING").andExpect(status().isBadRequest());
        setStatus(mvc, UUID.randomUUID(), "ACTIVE").andExpect(status().isNotFound());
    }
}
