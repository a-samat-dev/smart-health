package kz.samat.smarthealth.notificationservice.controller;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import kz.samat.smarthealth.notificationservice.TestcontainersConfig;
import kz.samat.smarthealth.notificationservice.config.RabbitMqConfig;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static kz.samat.smarthealth.notificationservice.controller.NotificationController.USER_ID_HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class MedicalRecordAnalysisListenerTest {

    private final UUID clientId = UUID.randomUUID();
    private final UUID appointmentId = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    /** Sends JSON the way sh-medical-record-analyzer does: no Java type header. */
    private void sendAnalysis(String json) {
        Message message = MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .build();
        rabbitTemplate.send(RabbitMqConfig.MEDICAL_RECORDS_EXCHANGE, RabbitMqConfig.MEDICAL_RECORD_ANALYZED_ROUTING_KEY,
                message);
    }

    @Test
    void tellsThePatientWhatTheAnalysisFound() throws Exception {
        sendAnalysis("""
                {"medicalRecordId": "%s", "appointmentId": "%s", "doctorId": "%s", "clientId": "%s",
                 "requestId":"%s", "recordUpdatedAt":"2026-11-11T10:00:00Z", "requestedAt":"2026-11-14T10:00:00Z",
                 "recommendation": "No signs of concern.", "notifications": [],
                 "analyzedAt": "2026-11-11T10:00:00Z", "someFieldAddedLater": true}
                """.formatted(UUID.randomUUID(), appointmentId, UUID.randomUUID(), clientId, UUID.randomUUID()));

        awaitNotifications(1);
        // sh-user-service is not running here, so the title is in Russian, the default language.
        mvc.perform(get("/api/v1/notifications").header(USER_ID_HEADER, clientId))
                .andExpect(jsonPath("$.items[0].type").value("MEDICAL_RECORD_ANALYZED"))
                .andExpect(jsonPath("$.items[0].title").value("Ваша медицинская запись проанализирована"))
                .andExpect(jsonPath("$.items[0].message").value("No signs of concern."))
                .andExpect(jsonPath("$.items[0].link").value("/visits/" + appointmentId))
                .andExpect(jsonPath("$.items[0].read").value(false));
    }

    @Test
    void movesAnIncompleteAnalysisToTheDeadLetterQueue() {
        String json = """
                {"appointmentId": "%s", "clientId": "%s", "summary": "No record id"}
                """.formatted(appointmentId, clientId);
        sendAnalysis(json);

        Message dead = rabbitTemplate.receive(RabbitMqConfig.MEDICAL_RECORD_ANALYZED_DEAD_LETTER_QUEUE, 20_000);
        assertThat(dead).isNotNull();
        assertThat(new String(dead.getBody(), StandardCharsets.UTF_8)).isEqualTo(json);
    }

    private void awaitNotifications(int count) throws Exception {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(10));
        while (true) {
            String body = mvc.perform(get("/api/v1/notifications").header(USER_ID_HEADER, clientId))
                    .andReturn().getResponse().getContentAsString();
            if (body.contains("\"totalItems\":" + count)) {
                return;
            }
            assertThat(Instant.now()).as("time waiting for the notification").isBefore(deadline);
            Thread.sleep(100);
        }
    }
}
