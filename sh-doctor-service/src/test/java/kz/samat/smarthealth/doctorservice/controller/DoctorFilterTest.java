package kz.samat.smarthealth.doctorservice.controller;

import java.util.UUID;

import kz.samat.smarthealth.doctorservice.TestcontainersConfig;
import kz.samat.smarthealth.doctorservice.UserServiceStub;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static kz.samat.smarthealth.doctorservice.TestDoctors.CARDIOLOGIST;
import static kz.samat.smarthealth.doctorservice.TestDoctors.DERMATOLOGIST;
import static kz.samat.smarthealth.doctorservice.TestDoctors.PEDIATRICIAN;
import static kz.samat.smarthealth.doctorservice.TestDoctors.doctorJsonIn;
import static kz.samat.smarthealth.doctorservice.TestDoctors.pdf;
import static kz.samat.smarthealth.doctorservice.TestDoctors.approve;
import static kz.samat.smarthealth.doctorservice.TestDoctors.register;
import static kz.samat.smarthealth.doctorservice.TestDoctors.uniqueLicenseNumber;
import static kz.samat.smarthealth.doctorservice.controller.DoctorController.USER_ID_HEADER;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The filters of the doctor list. Each test's doctors practise in a country of their own, so doctors other tests
 * register do not show up.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class DoctorFilterTest {

    private static final UserServiceStub userService = UserServiceStub.start();

    @Autowired
    private MockMvc mvc;

    private String country;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        registry.add("services.user-service", userService::uri);
        registry.add("services.notification-service", userService::uri);
    }

    @AfterAll
    static void stopStub() {
        userService.stop();
    }

    @BeforeEach
    void newCountry() {
        country = "Country " + UUID.randomUUID();
    }

    private void addDoctor(String firstName, String lastName, String city, int... specializationIds) throws Exception {
        UUID userId = userService.addUser(firstName, lastName);
        register(mvc, userId, doctorJsonIn(country, city, uniqueLicenseNumber(), specializationIds), pdf("license"))
                .andExpect(status().isCreated());
        approve(mvc, userId);
    }

    private ResultActions list(String... params) throws Exception {
        var request = get("/api/v1/doctors").header(USER_ID_HEADER, UUID.randomUUID()).param("country", country);
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mvc.perform(request).andExpect(status().isOk());
    }

    @Test
    void findsDoctorsByAnyPartsOfTheirNameInAnyCase() throws Exception {
        addDoctor("Aigerim", "Nurlanova", "Almaty", CARDIOLOGIST);
        addDoctor("Aliya", "Bekova", "Astana", PEDIATRICIAN);
        addDoctor("Nurlan", "Aliyev", "Almaty", CARDIOLOGIST);

        list("name", "nurl").andExpect(jsonPath("$.items[*].lastName", contains("Aliyev", "Nurlanova")));
        list("name", "NURL aig").andExpect(jsonPath("$.items[*].lastName", contains("Nurlanova")));
        list("name", "bekova aliya").andExpect(jsonPath("$.items[*].firstName", contains("Aliya")));
        list("name", "nobody").andExpect(jsonPath("$.items", empty()));
    }

    @Test
    void combinesSpecializationCountryAndCity() throws Exception {
        addDoctor("Aigerim", "Nurlanova", "Almaty", CARDIOLOGIST, DERMATOLOGIST);
        addDoctor("Aliya", "Bekova", "Astana", CARDIOLOGIST);
        addDoctor("Dana", "Omarova", "Almaty", PEDIATRICIAN);

        list().andExpect(jsonPath("$.totalItems").value(3));
        list("specializationId", String.valueOf(CARDIOLOGIST))
                .andExpect(jsonPath("$.items[*].lastName", contains("Bekova", "Nurlanova")));
        list("specializationId", String.valueOf(CARDIOLOGIST), "city", "almaty")
                .andExpect(jsonPath("$.items[*].lastName", contains("Nurlanova")));
        list("city", "ast").andExpect(jsonPath("$.items[*].lastName", contains("Bekova")));
    }

    /** A doctor with two matching specializations is still listed once. */
    @Test
    void listsEachDoctorOnce() throws Exception {
        addDoctor("Aigerim", "Nurlanova", "Almaty", CARDIOLOGIST, DERMATOLOGIST);

        list("specializationId", String.valueOf(CARDIOLOGIST)).andExpect(jsonPath("$.totalItems").value(1));
    }

    @Test
    void matchesTheCountryInAnyCaseButOnlyInFull() throws Exception {
        addDoctor("Aigerim", "Nurlanova", "Almaty", CARDIOLOGIST);

        mvc.perform(get("/api/v1/doctors").header(USER_ID_HEADER, UUID.randomUUID()).param("country", country.toUpperCase()))
                .andExpect(jsonPath("$.totalItems").value(1));
        mvc.perform(get("/api/v1/doctors").header(USER_ID_HEADER, UUID.randomUUID()).param("country", country.substring(0, 10)))
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    /** % and _ are searched for as themselves, not as wildcards. */
    @Test
    void treatsWildcardsAsText() throws Exception {
        addDoctor("Aigerim", "Nurlanova", "Almaty", CARDIOLOGIST);

        list("name", "%").andExpect(jsonPath("$.items", empty()));
        list("city", "_").andExpect(jsonPath("$.items", empty()));
    }

    @Test
    void listsTheCountriesAndCitiesThatHaveDoctors() throws Exception {
        addDoctor("Aigerim", "Nurlanova", "Almaty", CARDIOLOGIST);
        addDoctor("Aliya", "Bekova", "Astana", CARDIOLOGIST);
        addDoctor("Dana", "Omarova", "Almaty", PEDIATRICIAN);

        mvc.perform(get("/api/v1/locations").header(USER_ID_HEADER, UUID.randomUUID()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.country == '%s')].cities[*]".formatted(country), contains("Almaty", "Astana")))
                .andExpect(jsonPath("$[*].country", hasItem(country)));
    }
}
