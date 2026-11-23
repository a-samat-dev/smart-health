package kz.samat.smarthealth.notificationservice.controller;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

import kz.samat.smarthealth.notificationservice.TestcontainersConfig;
import kz.samat.smarthealth.notificationservice.config.RabbitMqConfig;
import kz.samat.smarthealth.notificationservice.service.UserClient;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static kz.samat.smarthealth.notificationservice.controller.NotificationController.USER_ID_HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class MedicalRecordInRussianTest {

    private final UUID clientId = UUID.randomUUID();
    private final UUID appointmentId = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @MockitoBean
    private UserClient userClient;

    private void sendRecord(String json) {
        Message message = MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .build();
        rabbitTemplate.send(RabbitMqConfig.MEDICAL_RECORDS_EXCHANGE, RabbitMqConfig.MEDICAL_RECORD_SAVED_ROUTING_KEY,
                message);
    }

    @Test
    void writesInTheLanguageThePatientChose() throws Exception {
        when(userClient.getLocale(clientId)).thenReturn(Locale.forLanguageTag("ru"));

        sendRecord("""
                {"id": "%s", "appointmentId": "%s", "doctorId": "%s", "clientId": "%s", "recommendation": "Rest",
                 "documents": [], "createdAt": "2026-11-11T10:00:00Z", "updatedAt": "2026-11-11T10:00:00Z"}
                """.formatted(UUID.randomUUID(), appointmentId, UUID.randomUUID(), clientId));

        awaitNotification();
        mvc.perform(get("/api/v1/notifications").header(USER_ID_HEADER, clientId))
                .andExpect(jsonPath("$.items[0].title").value("Врач обновил вашу медицинскую запись"))
                .andExpect(jsonPath("$.items[0].message").value("Врач оставил вам рекомендации. Хотите, чтобы мы их проанализировали?"));
    }

    private void awaitNotification() throws Exception {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(10));
        while (true) {
            String body = mvc.perform(get("/api/v1/notifications").header(USER_ID_HEADER, clientId))
                    .andReturn().getResponse().getContentAsString();
            if (body.contains("\"totalItems\":1")) {
                return;
            }
            assertThat(Instant.now()).as("time waiting for the notification").isBefore(deadline);
            Thread.sleep(100);
        }
    }
}
