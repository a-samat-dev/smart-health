package kz.samat.smarthealth.userservice.controller;

import java.security.KeyPair;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import kz.samat.smarthealth.userservice.TestcontainersConfig;
import kz.samat.smarthealth.userservice.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static kz.samat.smarthealth.userservice.TestUsers.claims;
import static kz.samat.smarthealth.userservice.TestUsers.createSession;
import static kz.samat.smarthealth.userservice.TestUsers.createUser;
import static kz.samat.smarthealth.userservice.TestUsers.PASSWORD;
import static kz.samat.smarthealth.userservice.TestUsers.field;
import static kz.samat.smarthealth.userservice.TestUsers.newUserJson;
import static kz.samat.smarthealth.userservice.TestUsers.uniqueEmail;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Roles: given by other services, listed in access tokens, and ADMIN for the configured accounts. */
@SpringBootTest(properties = "admin.emails=Root@Example.com,second-root@example.com,doctor-root@example.com,"
        + "patient-root@example.com")
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class RoleTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private KeyPair jwtKeyPair;

    @Autowired
    private UserService userService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void aNewUserIsAPatient() throws Exception {
        String user = createUser(mvc, uniqueEmail());

        assertThat(roles(user)).containsExactly("PATIENT");
        assertThat(field(user, "type")).isEqualTo("CLIENT");
    }

    @Test
    void signsUpAsADoctor() throws Exception {
        String user = createUser(mvc, uniqueEmail(), "DOCTOR");

        assertThat(roles(user)).containsExactly("DOCTOR");
        assertThat(field(user, "type")).isEqualTo("DOCTOR");
    }

    @Test
    void signsUpOnlyAsAPatientOrADoctor() throws Exception {
        for (String role : List.of("CLINIC_ADMIN", "ADMIN")) {
            mvc.perform(post("/api/v1/users").contentType(APPLICATION_JSON).content(newUserJson(uniqueEmail(), PASSWORD, role)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("You can sign up as a PATIENT or a DOCTOR"));
        }
    }

    @Test
    void aMinorCannotSignUpAsADoctor() throws Exception {
        mvc.perform(post("/api/v1/users").contentType(APPLICATION_JSON).content(
                        newUserJson(uniqueEmail(), PASSWORD, "DOCTOR").replace("1990-05-17", LocalDate.now().minusYears(15).toString())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You must be 18 or older to sign up as a doctor"));
    }

    @Test
    void anEmailHasOneAccountWithOneRole() throws Exception {
        String email = uniqueEmail();
        createUser(mvc, email, "PATIENT");

        mvc.perform(post("/api/v1/users").contentType(APPLICATION_JSON).content(newUserJson(email, PASSWORD, "DOCTOR")))
                .andExpect(status().isConflict());
    }

    @Test
    void otherServicesGiveAndTakeClinicAdmin() throws Exception {
        String userId = field(createUser(mvc, uniqueEmail()), "id");

        addRole(userId, "CLINIC_ADMIN");
        addRole(userId, "CLINIC_ADMIN");
        mvc.perform(get("/internal/v1/users/{id}", userId)).andExpect(jsonPath("$.roles", contains("PATIENT", "CLINIC_ADMIN")));
        mvc.perform(delete("/internal/v1/users/{id}/roles/{role}", userId, "CLINIC_ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", contains("PATIENT")));
    }

    @Test
    void aPatientCannotBecomeADoctor() throws Exception {
        String userId = field(createUser(mvc, uniqueEmail()), "id");

        mvc.perform(put("/internal/v1/users/{id}/type", userId).contentType(APPLICATION_JSON).content("""
                        {"type": "DOCTOR"}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("An account is either a patient or a doctor, chosen at sign-up, and cannot change"));
        mvc.perform(post("/internal/v1/users/{id}/roles", userId).contentType(APPLICATION_JSON).content("""
                        {"role": "DOCTOR"}
                        """))
                .andExpect(status().isConflict());
        mvc.perform(delete("/internal/v1/users/{id}/roles/{role}", userId, "PATIENT"))
                .andExpect(status().isConflict());
        mvc.perform(get("/internal/v1/users/{id}", userId)).andExpect(jsonPath("$.roles", contains("PATIENT")));
    }

    @Test
    void aDoctorStaysADoctor() throws Exception {
        String userId = field(createUser(mvc, uniqueEmail(), "DOCTOR"), "id");

        // sh-doctor-service confirms the role once the doctor profile is saved, which changes nothing.
        mvc.perform(put("/internal/v1/users/{id}/type", userId).contentType(APPLICATION_JSON).content("""
                        {"type": "DOCTOR"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", contains("DOCTOR")));
        mvc.perform(post("/internal/v1/users/{id}/roles", userId).contentType(APPLICATION_JSON).content("""
                        {"role": "PATIENT"}
                        """))
                .andExpect(status().isConflict());
        mvc.perform(put("/internal/v1/users/{id}/type", userId).contentType(APPLICATION_JSON).content("""
                        {"type": "CLIENT"}
                        """))
                .andExpect(status().isConflict());
        mvc.perform(delete("/internal/v1/users/{id}/roles/{role}", userId, "DOCTOR"))
                .andExpect(status().isConflict());
        addRole(userId, "CLINIC_ADMIN");
        mvc.perform(get("/internal/v1/users/{id}", userId)).andExpect(jsonPath("$.roles", contains("DOCTOR", "CLINIC_ADMIN")));
    }

    @Test
    void rejectsAnUnknownRoleAndUser() throws Exception {
        String userId = field(createUser(mvc, uniqueEmail()), "id");

        mvc.perform(post("/internal/v1/users/{id}/roles", userId).contentType(APPLICATION_JSON).content("""
                        {"role": "NURSE"}
                        """))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/internal/v1/users/{id}/roles", UUID.randomUUID()).contentType(APPLICATION_JSON).content("""
                        {"role": "ADMIN"}
                        """))
                .andExpect(status().isNotFound());
    }

    @Test
    void accessTokensListTheRoles() throws Exception {
        String email = uniqueEmail();
        String userId = field(createUser(mvc, email, "DOCTOR"), "id");
        addRole(userId, "CLINIC_ADMIN");

        String token = field(createSession(mvc, email), "accessToken");

        assertThat(claims(token, jwtKeyPair.getPublic()).get("roles", List.class)).containsExactly("DOCTOR", "CLINIC_ADMIN");
    }

    @Test
    void theConfiguredAccountBecomesAnAdminWhenItSignsUp() throws Exception {
        // Sign-up lower-cases the address; the setting matches whatever case it was written in.
        String user = createUser(mvc, "root@example.com");

        assertThat(roles(user)).containsExactly("ADMIN");
    }

    @Test
    void anAdministratorCannotBecomeADoctorOrAClinicAdmin() throws Exception {
        String userId = field(createUser(mvc, "second-root@example.com"), "id");

        mvc.perform(put("/internal/v1/users/{id}/type", userId).contentType(APPLICATION_JSON).content("""
                        {"type": "DOCTOR"}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("An administrator cannot also be a patient, a doctor or a clinic admin"));
        for (String role : List.of("CLINIC_ADMIN", "PATIENT")) {
            mvc.perform(post("/internal/v1/users/{id}/roles", userId).contentType(APPLICATION_JSON).content("""
                            {"role": "%s"}
                            """.formatted(role)))
                    .andExpect(status().isConflict());
        }
        addRole(userId, "ADMIN");
    }

    @Test
    void aDoctorOrClinicAdminCannotBecomeAnAdministrator() throws Exception {
        String userId = field(createUser(mvc, uniqueEmail()), "id");
        addRole(userId, "CLINIC_ADMIN");

        mvc.perform(post("/internal/v1/users/{id}/roles", userId).contentType(APPLICATION_JSON).content("""
                        {"role": "ADMIN"}
                        """))
                .andExpect(status().isConflict());
    }

    @Test
    void aConfiguredAccountThatIsAPatientIsMadeAnAdministratorAtStartup() throws Exception {
        String userId = field(createUser(mvc, "patient-root@example.com"), "id");
        mvc.perform(delete("/internal/v1/users/{id}/roles/{role}", userId, "ADMIN"))
                .andExpect(jsonPath("$.roles", contains("PATIENT")));

        userService.grantAdminRoles();

        mvc.perform(get("/internal/v1/users/{id}", userId)).andExpect(jsonPath("$.roles", contains("ADMIN")));
    }

    @Test
    void aConfiguredAccountThatIsADoctorIsNotMadeAnAdministratorAtStartup() throws Exception {
        String userId = field(createUser(mvc, "doctor-root@example.com"), "id");
        mvc.perform(delete("/internal/v1/users/{id}/roles/{role}", userId, "ADMIN")).andExpect(status().isOk());
        // Signing up with this email always makes an administrator, so the account is turned into a doctor here.
        jdbcTemplate.update("UPDATE user_service.user_roles SET role = 'DOCTOR' WHERE user_id = ?", UUID.fromString(userId));

        userService.grantAdminRoles();

        mvc.perform(get("/internal/v1/users/{id}", userId)).andExpect(jsonPath("$.roles", contains("DOCTOR")));
    }

    private void addRole(String userId, String role) throws Exception {
        mvc.perform(post("/internal/v1/users/{id}/roles", userId).contentType(APPLICATION_JSON).content("""
                        {"role": "%s"}
                        """.formatted(role)))
                .andExpect(status().isOk());
    }

    private static List<String> roles(String userJson) {
        return JsonPath.read(userJson, "$.roles");
    }
}
