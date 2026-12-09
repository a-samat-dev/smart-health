package kz.samat.smarthealth.userservice.controller;

import java.util.UUID;

import kz.samat.smarthealth.userservice.TestcontainersConfig;
import kz.samat.smarthealth.userservice.service.DoctorClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static kz.samat.smarthealth.userservice.TestUsers.createUser;
import static kz.samat.smarthealth.userservice.TestUsers.field;
import static kz.samat.smarthealth.userservice.TestUsers.uniqueEmail;
import static kz.samat.smarthealth.userservice.controller.UserController.USER_ID_HEADER;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** sh-doctor-service keeps doctors' names to search them, so it is told when a doctor changes theirs. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class DoctorNameTest {

    private static final String RENAMED = """
            {"firstName": "Aidana", "lastName": "Sarsenova", "phoneNumber": "+7 701 123 45 67", "dateOfBirth": "1990-05-17"}
            """;

    private static final String SAME_NAME = """
            {"firstName": "Aigerim", "lastName": "Nurlanova", "phoneNumber": "+7 701 999 99 99", "dateOfBirth": "1990-05-17"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private DoctorClient doctorClient;

    @Test
    void tellsTheDoctorServiceWhenADoctorChangesTheirName() throws Exception {
        String doctorId = field(createUser(mvc, uniqueEmail(), "DOCTOR"), "id");

        rename(doctorId, RENAMED);

        verify(doctorClient).updateName(UUID.fromString(doctorId), "Aidana", "Sarsenova");
    }

    @Test
    void staysQuietWhenTheNameIsTheSame() throws Exception {
        String doctorId = field(createUser(mvc, uniqueEmail(), "DOCTOR"), "id");

        rename(doctorId, SAME_NAME);

        verify(doctorClient, never()).updateName(any(), any(), any());
    }

    @Test
    void staysQuietForPatients() throws Exception {
        String patientId = field(createUser(mvc, uniqueEmail()), "id");

        rename(patientId, RENAMED);

        verify(doctorClient, never()).updateName(any(), any(), any());
    }

    private void rename(String userId, String body) throws Exception {
        mvc.perform(put("/api/v1/users/{id}", userId).header(USER_ID_HEADER, userId).contentType(APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
    }
}
