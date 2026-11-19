package kz.samat.smarthealth.medicalrecordservice.controller;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import kz.samat.smarthealth.medicalrecordservice.AppointmentServiceStub;
import kz.samat.smarthealth.medicalrecordservice.TestcontainersConfig;
import kz.samat.smarthealth.medicalrecordservice.config.RabbitMqConfig;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static kz.samat.smarthealth.medicalrecordservice.controller.MedicalRecordController.USER_ID_HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class MedicalRecordAnalysisControllerTest {

    private static final String RECORD_PATH = "/api/v1/appointments/{appointmentId}/medical-record";
    private static final String ANALYSIS_PATH = RECORD_PATH + "/analysis";

    private static final AppointmentServiceStub appointments = AppointmentServiceStub.start();

    private final UUID doctorId = UUID.randomUUID();
    private final UUID clientId = UUID.randomUUID();
    private final UUID someoneElse = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AmqpAdmin amqpAdmin;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private kz.samat.smarthealth.medicalrecordservice.repository.MedicalRecordAnalysisRepository analysisRepository;

    /** Stands in for sh-medical-record-analyzer's queue. */
    private String analyzerQueue;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        registry.add("services.appointment-service", appointments::uri);
    }

    @AfterAll
    static void stopStub() {
        appointments.stop();
    }

    @BeforeEach
    void bindAnalyzerQueue() {
        analyzerQueue = "test.medical-record-analysis-requested." + UUID.randomUUID();
        amqpAdmin.declareQueue(new Queue(analyzerQueue, false, false, false));
        amqpAdmin.declareBinding(BindingBuilder.bind(new Queue(analyzerQueue))
                .to(new TopicExchange(RabbitMqConfig.MEDICAL_RECORDS_EXCHANGE))
                .with(RabbitMqConfig.MEDICAL_RECORD_ANALYSIS_REQUESTED_ROUTING_KEY));
    }

    @AfterEach
    void deleteAnalyzerQueue() {
        amqpAdmin.deleteQueue(analyzerQueue);
    }

    /** A started visit whose doctor wrote "Rest"; returns the record's id. */
    private UUID savedRecord(UUID appointmentId) throws Exception {
        String body = mvc.perform(put(RECORD_PATH, appointmentId).header(USER_ID_HEADER, doctorId)
                        .contentType(APPLICATION_JSON).content("""
                                {"recommendation": "Rest"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    private UUID startedVisit() {
        return appointments.addAppointment(doctorId, clientId, Instant.now().minus(Duration.ofMinutes(5)));
    }

    private ResultActions requestAnalysis(UUID userId, UUID appointmentId) throws Exception {
        return mvc.perform(post(ANALYSIS_PATH, appointmentId).header(USER_ID_HEADER, userId)
                .contentType(APPLICATION_JSON).content("{\"timeZone\":\"Asia/Almaty\"}"));
    }

    private ResultActions getAnalysis(UUID userId, UUID appointmentId) throws Exception {
        return mvc.perform(get(ANALYSIS_PATH, appointmentId).header(USER_ID_HEADER, userId));
    }

    /** Sends JSON the way sh-medical-record-analyzer does: no Java type header. */
    private void sendResult(String json) {
        Message message = MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .build();
        rabbitTemplate.send(RabbitMqConfig.MEDICAL_RECORDS_EXCHANGE, RabbitMqConfig.MEDICAL_RECORD_ANALYZED_ROUTING_KEY,
                message);
    }

    private String resultJson(UUID recordId, UUID appointmentId) {
        var analysis = analysisRepository.findByMedicalRecordId(recordId).orElse(null);
        return """
                {"requestId":"%s", "medicalRecordId":"%s", "appointmentId":"%s", "doctorId":"%s", "clientId":"%s",
                 "recordUpdatedAt":"%s", "requestedAt":"%s", "recommendation":"Rest and drink water.",
                 "notifications":[], "analyzedAt":"2026-11-14T10:00:00Z", "timeZone":"Asia/Almaty"}
                """.formatted(analysis == null ? UUID.randomUUID() : analysis.getRequestId(), recordId,
                appointmentId, doctorId, clientId,
                analysis == null ? Instant.now() : analysis.getRecordUpdatedAt(),
                analysis == null ? Instant.now() : analysis.getRequestedAt());
    }

    @Test
    void thePatientAsksForItAndTheWholeRecordGoesToTheAnalyzer() throws Exception {
        UUID appointmentId = startedVisit();
        UUID recordId = savedRecord(appointmentId);

        requestAnalysis(clientId, appointmentId)
                .andExpect(status().isAccepted())
                .andExpect(header().string("Location", "/api/v1/appointments/" + appointmentId + "/medical-record/analysis"))
                .andExpect(jsonPath("$.medicalRecordId").value(recordId.toString()))
                .andExpect(jsonPath("$.status").value("REQUESTED"))
                .andExpect(jsonPath("$.summary").value(nullValue()));

        Message sent = rabbitTemplate.receive(analyzerQueue, 5000);
        assertThat(sent).as("a record for the analyzer").isNotNull();
        String json = new String(sent.getBody(), StandardCharsets.UTF_8);
        assertThat(JsonPath.<String>read(json, "$.id")).isEqualTo(recordId.toString());
        assertThat(JsonPath.<String>read(json, "$.appointmentId")).isEqualTo(appointmentId.toString());
        assertThat(JsonPath.<String>read(json, "$.clientId")).isEqualTo(clientId.toString());
        assertThat(JsonPath.<String>read(json, "$.recommendation")).isEqualTo("Rest");
        assertThat(JsonPath.<String>read(json, "$.timeZone")).isEqualTo("Asia/Almaty");
        assertThat(JsonPath.<String>read(json, "$.requestId")).isNotBlank();

        getAnalysis(doctorId, appointmentId).andExpect(jsonPath("$.status").value("REQUESTED"));
    }

    @Test
    void onlyThePatientAsksForIt() throws Exception {
        UUID appointmentId = startedVisit();
        savedRecord(appointmentId);

        requestAnalysis(doctorId, appointmentId).andExpect(status().isForbidden());
        requestAnalysis(someoneElse, appointmentId).andExpect(status().isForbidden());

        assertThat(rabbitTemplate.receive(analyzerQueue, 500)).isNull();
    }

    @Test
    void needsARecord() throws Exception {
        requestAnalysis(clientId, startedVisit()).andExpect(status().isNotFound());
    }

    @Test
    void isNotFoundUntilThePatientAsksForIt() throws Exception {
        UUID appointmentId = startedVisit();
        savedRecord(appointmentId);

        getAnalysis(clientId, appointmentId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message")
                        .value("The medical record of appointment " + appointmentId + " has not been analyzed"));
        getAnalysis(someoneElse, appointmentId).andExpect(status().isForbidden());
    }

    @Test
    void storesTheAnalyzersResult() throws Exception {
        UUID appointmentId = startedVisit();
        UUID recordId = savedRecord(appointmentId);
        requestAnalysis(clientId, appointmentId).andExpect(status().isAccepted());

        sendResult(resultJson(recordId, appointmentId));

        awaitStatus(appointmentId, "COMPLETED");
        getAnalysis(clientId, appointmentId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendation").value("Rest and drink water."))
                .andExpect(jsonPath("$.analyzedAt").value("2026-11-14T10:00:00Z"));
        mvc.perform(get(RECORD_PATH, appointmentId).header(USER_ID_HEADER, clientId))
                .andExpect(jsonPath("$.aiRecommendation").value("Rest and drink water."));

        // Asking again analyzes the record anew.
        requestAnalysis(clientId, appointmentId)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("REQUESTED"))
                .andExpect(jsonPath("$.summary").value(nullValue()));
    }

    @Test
    void ignoresAResultForAnUnknownRecord() {
        String json = resultJson(UUID.randomUUID(), UUID.randomUUID());
        sendResult(json);

        assertThat(rabbitTemplate.receive(RabbitMqConfig.MEDICAL_RECORD_ANALYZED_DEAD_LETTER_QUEUE, 500)).isNull();
    }

    @Test
    void movesAnIncompleteResultToTheDeadLetterQueue() {
        String json = """
                {"appointmentId": "%s", "summary": "No record id"}
                """.formatted(UUID.randomUUID());
        sendResult(json);

        assertDeadLettered(json);
    }

    @Test
    void refusesAnUnknownTimeZone() throws Exception {
        UUID appointmentId = startedVisit();
        savedRecord(appointmentId);
        mvc.perform(post(ANALYSIS_PATH, appointmentId).header(USER_ID_HEADER, clientId)
                        .contentType(APPLICATION_JSON).content("{\"timeZone\":\"Bad/Zone\"}"))
                .andExpect(status().isBadRequest());
        assertThat(rabbitTemplate.receive(analyzerQueue, 200)).isNull();
    }

    @Test
    void ignoresResultsAfterTheDoctorUpdatesTheRecommendation() throws Exception {
        UUID appointmentId = startedVisit();
        UUID recordId = savedRecord(appointmentId);
        requestAnalysis(clientId, appointmentId).andExpect(status().isAccepted());
        String oldResult = resultJson(recordId, appointmentId);
        mvc.perform(put(RECORD_PATH, appointmentId).header(USER_ID_HEADER, doctorId)
                        .contentType(APPLICATION_JSON).content("{\"recommendation\":\"Walk daily\"}"))
                .andExpect(status().isOk());
        sendResult(oldResult);
        // A second new analysis proves that the old message has been handled before checking the record.
        requestAnalysis(clientId, appointmentId).andExpect(status().isAccepted());
        sendResult(resultJson(recordId, appointmentId));
        awaitStatus(appointmentId, "COMPLETED");
        mvc.perform(get(RECORD_PATH, appointmentId).header(USER_ID_HEADER, clientId))
                .andExpect(jsonPath("$.recommendation").value("Walk daily"))
                .andExpect(jsonPath("$.aiRecommendation").value("Rest and drink water."));
    }

    private void assertDeadLettered(String json) {
        Message dead = rabbitTemplate.receive(RabbitMqConfig.MEDICAL_RECORD_ANALYZED_DEAD_LETTER_QUEUE, 20_000);
        assertThat(dead).isNotNull();
        assertThat(new String(dead.getBody(), StandardCharsets.UTF_8)).isEqualTo(json);
    }

    private void awaitStatus(UUID appointmentId, String expected) throws Exception {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(10));
        while (true) {
            String body = getAnalysis(clientId, appointmentId).andReturn().getResponse().getContentAsString();
            if (expected.equals(JsonPath.read(body, "$.status"))) {
                return;
            }
            assertThat(Instant.now()).as("time waiting for the analysis").isBefore(deadline);
            Thread.sleep(100);
        }
    }
}
