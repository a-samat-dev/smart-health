package kz.samat.smarthealth.notificationservice.controller;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import kz.samat.smarthealth.notificationservice.TestcontainersConfig;
import kz.samat.smarthealth.notificationservice.config.RabbitMqConfig;
import kz.samat.smarthealth.notificationservice.model.dto.UserDto;
import kz.samat.smarthealth.notificationservice.service.UserClient;
import org.junit.jupiter.api.BeforeEach;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class AppointmentRecommendationListenerTest {

    private static final String RECOMMENDATION = "Drink plenty of water and rest.";

    private final UUID clientId = UUID.randomUUID();
    private final UUID appointmentId = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @MockitoBean
    private UserClient userClient;

    @BeforeEach
    void patientReadsEnglish() {
        when(userClient.getLocale(any())).thenReturn(Locale.ENGLISH);
    }

    @Test
    void tellsThePatientTheRecommendation() throws Exception {
        sendAppointment(appointmentJson(appointmentId, clientId, RECOMMENDATION));

        awaitNotifications(clientId, 1);
        mvc.perform(get("/api/v1/notifications").header(USER_ID_HEADER, clientId))
                .andExpect(jsonPath("$.items[0].type").value("APPOINTMENT_RECOMMENDATION"))
                .andExpect(jsonPath("$.items[0].title").value("A recommendation for your visit"))
                .andExpect(jsonPath("$.items[0].message").value(RECOMMENDATION))
                .andExpect(jsonPath("$.items[0].link").value("/visits/" + appointmentId))
                .andExpect(jsonPath("$.items[0].read").value(false));
    }

    @Test
    void writesTheTitleInThePatientsLanguage() throws Exception {
        when(userClient.getLocale(clientId)).thenReturn(Locale.forLanguageTag("ru"));

        sendAppointment(appointmentJson(appointmentId, clientId, RECOMMENDATION));

        awaitNotifications(clientId, 1);
        mvc.perform(get("/api/v1/notifications").header(USER_ID_HEADER, clientId))
                .andExpect(jsonPath("$.items[0].title").value("Рекомендация к вашему визиту"));
    }

    @Test
    void givesGuardiansACopyTitledWithTheDependentsName() throws Exception {
        UUID guardianId = UUID.randomUUID();
        when(userClient.getGuardians(clientId)).thenReturn(List.of(new UserDto(guardianId, "Asel", "Omarova", "EN")));
        when(userClient.getUser(clientId)).thenReturn(Optional.of(new UserDto(clientId, "Dana", "Omarova", "EN")));

        sendAppointment(appointmentJson(appointmentId, clientId, RECOMMENDATION));

        awaitNotifications(guardianId, 1);
        mvc.perform(get("/api/v1/notifications").header(USER_ID_HEADER, guardianId))
                .andExpect(jsonPath("$.items[0].type").value("DEPENDENT_APPOINTMENT_RECOMMENDATION"))
                .andExpect(jsonPath("$.items[0].title").value("Dana Omarova: A recommendation for your visit"))
                .andExpect(jsonPath("$.items[0].message").value(RECOMMENDATION))
                .andExpect(jsonPath("$.items[0].link").value("/visits/" + appointmentId));
    }

    @Test
    void ignoresARecommendationDeliveredAgain() throws Exception {
        String json = appointmentJson(appointmentId, clientId, RECOMMENDATION);
        sendAppointment(json);
        awaitNotifications(clientId, 1);

        sendAppointment(json);
        // A second appointment of the same patient shows that the repeated message was handled before it.
        sendAppointment(appointmentJson(UUID.randomUUID(), clientId, RECOMMENDATION));

        awaitNotifications(clientId, 2);
    }

    @Test
    void movesAMessageWithoutARecommendationToTheDeadLetterQueue() {
        String json = appointmentJson(appointmentId, clientId, null);
        sendAppointment(json);

        Message dead = rabbitTemplate.receive(RabbitMqConfig.APPOINTMENT_RECOMMENDATION_SAVED_DEAD_LETTER_QUEUE, 20_000);
        assertThat(dead).isNotNull();
        assertThat(new String(dead.getBody(), StandardCharsets.UTF_8)).isEqualTo(json);
    }

    /** The whole appointment, as sh-dummy-appointment-recommender sends it. */
    private static String appointmentJson(UUID id, UUID clientId, String recommendation) {
        return """
                {"id": "%s", "doctorId": "%s", "doctorName": "Aigerim Bekova", "clientId": "%s",
                 "clientName": "Dana Omarova", "specializationId": "%s", "specializationName": "Allergist",
                 "clinicId": "%s", "clinicName": "City Clinic", "startTime": "2026-12-08T20:00:00Z",
                 "endTime": "2026-12-08T20:30:00Z", "notes": "Sneezing", "status": "BOOKED",
                 "recommendation": %s, "recommendedAt": "2026-12-08T20:45:00Z",
                 "createdAt": "2026-12-01T10:00:00Z", "updatedAt": "2026-12-08T20:45:00Z"}
                """.formatted(id, UUID.randomUUID(), clientId, UUID.randomUUID(), UUID.randomUUID(),
                recommendation == null ? "null" : "\"" + recommendation + "\"");
    }

    private void sendAppointment(String json) {
        Message message = MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .build();
        rabbitTemplate.send(RabbitMqConfig.APPOINTMENTS_EXCHANGE,
                RabbitMqConfig.APPOINTMENT_RECOMMENDATION_SAVED_ROUTING_KEY, message);
    }

    /** Waits until the user has exactly this many notifications, failing if more arrive. */
    private void awaitNotifications(UUID userId, int count) throws Exception {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(10));
        while (true) {
            String body = mvc.perform(get("/api/v1/notifications").header(USER_ID_HEADER, userId))
                    .andReturn().getResponse().getContentAsString();
            assertThat(body).doesNotContain("\"totalItems\":" + (count + 1));
            if (body.contains("\"totalItems\":" + count)) {
                return;
            }
            assertThat(Instant.now()).as("time waiting for the notifications").isBefore(deadline);
            Thread.sleep(100);
        }
    }
}
