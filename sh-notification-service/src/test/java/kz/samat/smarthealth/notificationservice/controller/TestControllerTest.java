package kz.samat.smarthealth.notificationservice.controller;

import java.util.Map;
import java.util.UUID;

import kz.samat.smarthealth.notificationservice.TestcontainersConfig;
import kz.samat.smarthealth.notificationservice.repository.DeviceTokenRepository;
import kz.samat.smarthealth.notificationservice.service.PushSender;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static kz.samat.smarthealth.notificationservice.controller.DeviceTokenController.USER_ROLES_HEADER;
import static kz.samat.smarthealth.notificationservice.controller.NotificationController.USER_ID_HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "push.test-user-id=")
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class TestControllerTest {

    private final UUID patientId = UUID.randomUUID();
    private final String token = "token-" + UUID.randomUUID();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private DeviceTokenRepository deviceTokenRepository;

    @MockitoBean
    private PushSender pushSender;

    private ResultActions register(UUID userId, String roles, String deviceToken) throws Exception {
        return mvc.perform(post("/api/v1/device-tokens").header(USER_ID_HEADER, userId).header(USER_ROLES_HEADER, roles)
                .contentType(APPLICATION_JSON).content("{\"token\": \"%s\"}".formatted(deviceToken)));
    }

    @Test
    void thePatientGetsHelloWorldAndAnswersYes() throws Exception {
        when(pushSender.send(any(), anyMap())).thenReturn(true);
        register(patientId, "PATIENT", token).andExpect(status().isNoContent());

        mvc.perform(post("/test").param("userId", patientId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(patientId.toString()))
                .andExpect(jsonPath("$.devices").value(1));
        verify(pushSender).send(token, Map.of("type", "TEST", "title", "Smart Health", "body", "Hello world",
                "userId", patientId.toString(), "actions", """
                        [{"id":"yes","label":"Yes","method":"POST","path":"/notification-service/test/yes"},\
                        {"id":"no","label":"No"}]"""));

        mvc.perform(post("/test/yes").header(USER_ID_HEADER, patientId)).andExpect(status().isNoContent());
    }

    @Test
    void onlyPatientsRegisterPhones() throws Exception {
        register(patientId, "DOCTOR,CLINIC_ADMIN", token).andExpect(status().isForbidden());
        assertThat(deviceTokenRepository.findById(token)).isEmpty();
    }

    @Test
    void aPhoneMovesToWhoeverSignsInOnItLast() throws Exception {
        UUID nextPatient = UUID.randomUUID();
        register(patientId, "PATIENT", token).andExpect(status().isNoContent());
        register(nextPatient, "PATIENT", token).andExpect(status().isNoContent());

        assertThat(deviceTokenRepository.findById(token)).get()
                .satisfies(device -> assertThat(device.getUserId()).isEqualTo(nextPatient));
    }

    @Test
    void signingOutStopsThePushes() throws Exception {
        register(patientId, "PATIENT", token).andExpect(status().isNoContent());

        // Someone else cannot remove the patient's phone.
        mvc.perform(delete("/api/v1/device-tokens/{token}", token).header(USER_ID_HEADER, UUID.randomUUID()))
                .andExpect(status().isNoContent());
        assertThat(deviceTokenRepository.findById(token)).isPresent();

        mvc.perform(delete("/api/v1/device-tokens/{token}", token).header(USER_ID_HEADER, patientId))
                .andExpect(status().isNoContent());
        mvc.perform(post("/test").param("userId", patientId.toString())).andExpect(status().isNotFound());
        verify(pushSender, never()).send(any(), anyMap());
    }

    @Test
    void aTokenFirebaseNoLongerKnowsIsForgotten() throws Exception {
        when(pushSender.send(eq(token), anyMap())).thenReturn(false);
        register(patientId, "PATIENT", token).andExpect(status().isNoContent());

        mvc.perform(post("/test").param("userId", patientId.toString())).andExpect(status().isNotFound());
        assertThat(deviceTokenRepository.findById(token)).isEmpty();
    }

    @Test
    void withoutAPatientNamedItIsABadRequest() throws Exception {
        mvc.perform(post("/test")).andExpect(status().isBadRequest());
    }
}
