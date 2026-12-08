package kz.samat.smarthealth.userservice.controller;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpServer;
import kz.samat.smarthealth.userservice.TestcontainersConfig;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static kz.samat.smarthealth.userservice.TestUsers.createUser;
import static kz.samat.smarthealth.userservice.TestUsers.field;
import static kz.samat.smarthealth.userservice.TestUsers.uniqueEmail;
import static kz.samat.smarthealth.userservice.controller.UserController.USER_ID_HEADER;
import static kz.samat.smarthealth.userservice.controller.UserController.USER_ROLES_HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Patients under 18, their guardians, and what being one's dependent rules out. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class GuardianshipTest {

    private static final String GUARDIANSHIPS = "/api/v1/guardianships";
    private static final String CHILD_BIRTH_DATE = LocalDate.now().minusYears(12).toString();
    private static final String ADULT_BIRTH_DATE = "1985-03-01";

    /** The notifications sent to sh-notification-service, as JSON. */
    private static final List<String> notifications = new CopyOnWriteArrayList<>();
    private static final HttpServer notificationService = startNotificationService();

    @Autowired
    private MockMvc mvc;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        registry.add("services.notification-service",
                () -> "http://localhost:" + notificationService.getAddress().getPort());
    }

    @AfterAll
    static void stopNotificationService() {
        notificationService.stop(0);
    }

    @Test
    void aMinorIsMarkedAsOne() throws Exception {
        String childId = user("Dana", CHILD_BIRTH_DATE);
        String adultId = user("Asel", ADULT_BIRTH_DATE);

        mvc.perform(get("/api/v1/users/{id}", childId).header(USER_ID_HEADER, childId)).andExpect(jsonPath("$.minor").value(true));
        mvc.perform(get("/internal/v1/users/{id}", adultId)).andExpect(jsonPath("$.minor").value(false));
    }

    @Test
    void aMinorFindsAnAdultAndTheyBecomeTheirGuardian() throws Exception {
        String childId = user("Dana", CHILD_BIRTH_DATE);
        String guardianEmail = uniqueEmail();
        String guardianId = user(guardianEmail, "Asel", ADULT_BIRTH_DATE);

        mvc.perform(get("/api/v1/guardian-candidates").param("query", guardianEmail.toUpperCase()).header(USER_ID_HEADER, childId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains(guardianId)))
                .andExpect(jsonPath("$[0].email").doesNotExist());

        String guardianshipId = field(ask(childId, guardianId).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.dependent.dateOfBirth").value(CHILD_BIRTH_DATE))
                .andReturn().getResponse().getContentAsString(), "id");
        assertThat(notificationsFor(guardianId)).anyMatch(json -> json.contains("GUARDIANSHIP_REQUESTED"));
        mvc.perform(get("/internal/v1/users/{id}/guardians", childId)).andExpect(jsonPath("$", hasSize(0)));

        accept(guardianshipId, guardianId).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACCEPTED"));

        assertThat(notificationsFor(childId)).anyMatch(json -> json.contains("GUARDIANSHIP_ACCEPTED"));
        mvc.perform(get("/internal/v1/users/{id}/guardians", childId)).andExpect(jsonPath("$[*].id", contains(guardianId)));
        mvc.perform(get(GUARDIANSHIPS).header(USER_ID_HEADER, guardianId))
                .andExpect(jsonPath("$[*].dependent.id", contains(childId)));
    }

    @Test
    void onlyMinorsAskAndOnlyAdultsAreAsked() throws Exception {
        String childId = user("Dana", CHILD_BIRTH_DATE);
        String otherChildId = user("Timur", CHILD_BIRTH_DATE);
        String adultId = user("Asel", ADULT_BIRTH_DATE);
        String otherAdultId = user("Marat", ADULT_BIRTH_DATE);

        ask(adultId, otherAdultId).andExpect(status().isForbidden());
        ask(childId, otherChildId).andExpect(status().isBadRequest());
        ask(childId, childId).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/guardian-candidates").param("query", "Asel").header(USER_ID_HEADER, adultId))
                .andExpect(status().isForbidden());
    }

    @Test
    void aDependentHasAtMostTwoGuardians() throws Exception {
        String childId = user("Dana", CHILD_BIRTH_DATE);

        ask(childId, user("Asel", ADULT_BIRTH_DATE)).andExpect(status().isCreated());
        String secondId = user("Marat", ADULT_BIRTH_DATE);
        ask(childId, secondId).andExpect(status().isCreated());
        ask(childId, secondId).andExpect(status().isConflict());
        ask(childId, user("Erlan", ADULT_BIRTH_DATE))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("You can have at most 2 guardians"));
    }

    @Test
    void aGuardianHasAtMostTenDependents() throws Exception {
        String guardianId = user("Asel", ADULT_BIRTH_DATE);
        for (int i = 0; i < 10; i++) {
            String childId = user("Dana", CHILD_BIRTH_DATE);
            accept(field(ask(childId, guardianId).andReturn().getResponse().getContentAsString(), "id"), guardianId)
                    .andExpect(status().isOk());
        }

        ask(user("Timur", CHILD_BIRTH_DATE), guardianId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A guardian can have at most 10 dependents"));
    }

    @Test
    void onlyTheGuardianAcceptsAndEndsAGuardianship() throws Exception {
        String childId = user("Dana", CHILD_BIRTH_DATE);
        String guardianId = user("Asel", ADULT_BIRTH_DATE);
        String id = field(ask(childId, guardianId).andReturn().getResponse().getContentAsString(), "id");

        accept(id, childId).andExpect(status().isForbidden());
        accept(id, guardianId).andExpect(status().isOk());
        mvc.perform(delete(GUARDIANSHIPS + "/{id}", id).header(USER_ID_HEADER, childId)).andExpect(status().isForbidden());
        mvc.perform(delete(GUARDIANSHIPS + "/{id}", id).header(USER_ID_HEADER, user("Marat", ADULT_BIRTH_DATE)))
                .andExpect(status().isForbidden());

        mvc.perform(delete(GUARDIANSHIPS + "/{id}", id).header(USER_ID_HEADER, guardianId)).andExpect(status().isNoContent());

        assertThat(notificationsFor(childId)).anyMatch(json -> json.contains("GUARDIANSHIP_ENDED"));
        mvc.perform(get(GUARDIANSHIPS).header(USER_ID_HEADER, childId)).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void aDependentWithdrawsARequestNotAnsweredYet() throws Exception {
        String childId = user("Dana", CHILD_BIRTH_DATE);
        String id = field(ask(childId, user("Asel", ADULT_BIRTH_DATE)).andReturn().getResponse().getContentAsString(), "id");

        mvc.perform(delete(GUARDIANSHIPS + "/{id}", id).header(USER_ID_HEADER, childId)).andExpect(status().isNoContent());
        mvc.perform(get(GUARDIANSHIPS).header(USER_ID_HEADER, childId)).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void minorsAndDependentsCannotBecomeDoctorsOrClinicAdmins() throws Exception {
        String childId = user("Dana", CHILD_BIRTH_DATE);

        // A patient never becomes a doctor, whatever their age.
        addRole(childId, "DOCTOR").andExpect(status().isConflict());
        addRole(childId, "CLINIC_ADMIN").andExpect(status().isForbidden());
        addRole(user("Asel", ADULT_BIRTH_DATE), "CLINIC_ADMIN").andExpect(status().isOk());
    }

    @Test
    void aDoctorCannotBeAGuardian() throws Exception {
        String childId = user("Dana", CHILD_BIRTH_DATE);
        String doctorId = field(createUser(mvc, uniqueEmail(), "DOCTOR"), "id");

        ask(childId, doctorId)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A guardian must be an adult patient"));
    }

    @Test
    void aDependentCannotChangeTheirDateOfBirth() throws Exception {
        String childId = user("Dana", CHILD_BIRTH_DATE);
        String guardianId = user("Asel", ADULT_BIRTH_DATE);
        accept(field(ask(childId, guardianId).andReturn().getResponse().getContentAsString(), "id"), guardianId);

        updateProfile(childId, "Dana", ADULT_BIRTH_DATE).andExpect(status().isForbidden());
        updateProfile(childId, "Dana Updated", CHILD_BIRTH_DATE).andExpect(status().isOk());
    }

    private ResultActions ask(String dependentId, String guardianId) throws Exception {
        return mvc.perform(post(GUARDIANSHIPS).header(USER_ID_HEADER, dependentId).header(USER_ROLES_HEADER, "PATIENT")
                .contentType(APPLICATION_JSON).content("""
                        {"guardianId": "%s"}
                        """.formatted(guardianId)));
    }

    private ResultActions accept(String guardianshipId, String userId) throws Exception {
        return mvc.perform(patch(GUARDIANSHIPS + "/{id}", guardianshipId).header(USER_ID_HEADER, userId)
                .contentType(APPLICATION_JSON).content("""
                        {"status": "ACCEPTED"}
                        """));
    }

    private ResultActions addRole(String userId, String role) throws Exception {
        return mvc.perform(post("/internal/v1/users/{id}/roles", userId).contentType(APPLICATION_JSON).content("""
                {"role": "%s"}
                """.formatted(role)));
    }

    private ResultActions updateProfile(String userId, String firstName, String dateOfBirth) throws Exception {
        return mvc.perform(put("/api/v1/users/{id}", userId).header(USER_ID_HEADER, userId).contentType(APPLICATION_JSON)
                .content("""
                        {"firstName": "%s", "lastName": "Omarova", "phoneNumber": "+7 701 123 45 67", "dateOfBirth": "%s"}
                        """.formatted(firstName, dateOfBirth)));
    }

    private String user(String firstName, String dateOfBirth) throws Exception {
        return user(uniqueEmail(), firstName, dateOfBirth);
    }

    /** Signs up a patient with the date of birth and returns their id. */
    private String user(String email, String firstName, String dateOfBirth) throws Exception {
        String id = field(createUser(mvc, email), "id");
        updateProfile(id, firstName, dateOfBirth).andExpect(status().isOk());
        return id;
    }

    private static List<String> notificationsFor(String userId) {
        return notifications.stream().filter(json -> userId.equals(JsonPath.read(json, "$.userId"))).toList();
    }

    private static HttpServer startNotificationService() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/internal/v1/notifications", exchange -> {
                notifications.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                exchange.sendResponseHeaders(201, -1);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
