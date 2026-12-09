package kz.samat.smarthealth.doctorservice.controller;

import java.util.UUID;

import kz.samat.smarthealth.doctorservice.TestcontainersConfig;
import kz.samat.smarthealth.doctorservice.UserServiceStub;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static kz.samat.smarthealth.doctorservice.TestDoctors.doctorJson;
import static kz.samat.smarthealth.doctorservice.TestDoctors.pdf;
import static kz.samat.smarthealth.doctorservice.TestDoctors.register;
import static kz.samat.smarthealth.doctorservice.TestDoctors.registerDoctor;
import static kz.samat.smarthealth.doctorservice.controller.DoctorController.USER_ID_HEADER;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The endpoints other services call directly, without going through the gateway. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class InternalDoctorControllerTest {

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

    @Test
    void returnsManyDoctorsAtOnceWhateverTheirStatus() throws Exception {
        UUID active = userService.addUser("Aigerim", "Nurlanova");
        registerDoctor(mvc, active);
        UUID pending = userService.addUser("Dana", "Omarova");
        register(mvc, pending, doctorJson(), pdf("license")).andExpect(status().isCreated());

        mvc.perform(get("/internal/v1/doctors").param("ids", active.toString(), pending.toString(),
                        UUID.randomUUID().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[*].userId", containsInAnyOrder(active.toString(), pending.toString())))
                .andExpect(jsonPath("$[*].lastName", containsInAnyOrder("Nurlanova", "Omarova")));
    }

    @Test
    void takesTheDoctorsNewNameFromTheUserService() throws Exception {
        UUID doctorId = userService.addUser("Aigerim", "Nurlanova");
        registerDoctor(mvc, doctorId);

        mvc.perform(put("/internal/v1/doctors/{id}/name", doctorId).contentType(APPLICATION_JSON).content("""
                        {"firstName": "Aidana", "lastName": "Sarsenova"}
                        """))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/doctors/{id}", doctorId).header(USER_ID_HEADER, doctorId))
                .andExpect(jsonPath("$.firstName").value("Aidana"))
                .andExpect(jsonPath("$.lastName").value("Sarsenova"));
        mvc.perform(get("/api/v1/doctors").param("name", "sarsen").param("size", "100"))
                .andExpect(jsonPath("$.items[?(@.userId == '%s')]".formatted(doctorId)).exists());
    }

    @Test
    void answersNotFoundForAUserWhoIsNotADoctor() throws Exception {
        mvc.perform(put("/internal/v1/doctors/{id}/name", UUID.randomUUID()).contentType(APPLICATION_JSON).content("""
                        {"firstName": "Aidana", "lastName": "Sarsenova"}
                        """))
                .andExpect(status().isNotFound());
    }
}
