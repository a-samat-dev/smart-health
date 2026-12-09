package kz.samat.smarthealth.medicalrecordservice.controller;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import kz.samat.smarthealth.medicalrecordservice.AppointmentServiceStub;
import kz.samat.smarthealth.medicalrecordservice.TestcontainersConfig;
import kz.samat.smarthealth.medicalrecordservice.config.RabbitMqConfig;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static kz.samat.smarthealth.medicalrecordservice.controller.MedicalRecordController.USER_ID_HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class MedicalRecordControllerTest {

    private static final String RECORD_PATH = "/api/v1/appointments/{appointmentId}/medical-record";
    private static final String DOCUMENTS_PATH = RECORD_PATH + "/documents";
    private static final String DOCUMENT_PATH = DOCUMENTS_PATH + "/{documentId}";

    private static final AppointmentServiceStub appointments = AppointmentServiceStub.start();

    private static final byte[] PDF_CONTENT = "%PDF-1.7 blood test".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] PNG_CONTENT = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0};

    private final UUID doctorId = UUID.randomUUID();
    private final UUID clientId = UUID.randomUUID();
    private final UUID someoneElse = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        registry.add("services.appointment-service", appointments::uri);
    }

    @AfterAll
    static void stopStub() {
        appointments.stop();
    }

    @AfterEach
    void resetStub() {
        appointments.setFailing(false);
    }

    private UUID startedVisit() {
        return appointments.addAppointment(doctorId, clientId, Instant.now().minus(Duration.ofMinutes(5)));
    }

    private UUID upcomingVisit() {
        return appointments.addAppointment(doctorId, clientId, Instant.now().plus(Duration.ofMinutes(5)));
    }

    private ResultActions recommend(UUID userId, UUID appointmentId, String recommendation) throws Exception {
        return mvc.perform(put(RECORD_PATH, appointmentId).header(USER_ID_HEADER, userId).contentType(APPLICATION_JSON)
                .content("""
                        {"recommendation": "%s"}
                        """.formatted(recommendation)));
    }

    private ResultActions attach(UUID userId, UUID appointmentId, MockMultipartFile file) throws Exception {
        return mvc.perform(multipart(DOCUMENTS_PATH, appointmentId).file(file).header(USER_ID_HEADER, userId));
    }

    private static MockMultipartFile pdf() {
        return new MockMultipartFile("file", "blood-test.pdf", "application/pdf", PDF_CONTENT);
    }

    private String attachedId(UUID appointmentId) throws Exception {
        String body = attach(doctorId, appointmentId, pdf()).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    @Nested
    class VisitRecommendation {

        private static final String VISIT_RECOMMENDATION_PATH =
                "/internal/v1/appointments/{appointmentId}/medical-record/visit-recommendation";

        private ResultActions recommendVisit(UUID appointmentId, String recommendation) throws Exception {
            return mvc.perform(put(VISIT_RECOMMENDATION_PATH, appointmentId).contentType(APPLICATION_JSON).content("""
                    {"doctorId": "%s", "clientId": "%s", "recommendation": "%s"}
                    """.formatted(doctorId, clientId, recommendation)));
        }

        @Test
        void createsTheRecordForAVisitThatHasNone() throws Exception {
            UUID appointmentId = UUID.randomUUID();

            recommendVisit(appointmentId, "  Drink enough water.  ")
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.appointmentId").value(appointmentId.toString()))
                    .andExpect(jsonPath("$.visitRecommendation").value("Drink enough water."))
                    .andExpect(jsonPath("$.visitRecommendedAt").isNotEmpty())
                    .andExpect(jsonPath("$.recommendation").value(nullValue()));
            mvc.perform(get(RECORD_PATH, appointmentId).header(USER_ID_HEADER, clientId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.visitRecommendation").value("Drink enough water."));
        }

        @Test
        void addsItToTheDoctorsRecordAndKeepsTheirs() throws Exception {
            UUID appointmentId = startedVisit();
            recommend(doctorId, appointmentId, "Rest").andExpect(status().isCreated());

            recommendVisit(appointmentId, "Drink enough water.")
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.recommendation").value("Rest"))
                    .andExpect(jsonPath("$.visitRecommendation").value("Drink enough water."));
            recommend(doctorId, appointmentId, "Rest more")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.visitRecommendation").value("Drink enough water."));
        }

        @Test
        void isSetOnlyOnce() throws Exception {
            UUID appointmentId = UUID.randomUUID();
            recommendVisit(appointmentId, "Drink enough water.").andExpect(status().isCreated());

            recommendVisit(appointmentId, "Sleep more.").andExpect(status().isConflict());
            mvc.perform(get(RECORD_PATH, appointmentId).header(USER_ID_HEADER, doctorId))
                    .andExpect(jsonPath("$.visitRecommendation").value("Drink enough water."));
        }

        @Test
        void rejectsAnEmptyRecommendation() throws Exception {
            recommendVisit(UUID.randomUUID(), " ").andExpect(status().isBadRequest());
        }
    }

    @Nested
    class Recommendation {

        @Test
        void theDoctorWritesItOnceTheVisitHasStarted() throws Exception {
            UUID appointmentId = startedVisit();

            recommend(doctorId, appointmentId, "  Walk 30 minutes a day.  ")
                    .andExpect(status().isCreated())
                    .andExpect(header().string("Location", "/api/v1/appointments/" + appointmentId + "/medical-record"))
                    .andExpect(jsonPath("$.appointmentId").value(appointmentId.toString()))
                    .andExpect(jsonPath("$.doctorId").value(doctorId.toString()))
                    .andExpect(jsonPath("$.clientId").value(clientId.toString()))
                    .andExpect(jsonPath("$.recommendation").value("Walk 30 minutes a day."))
                    .andExpect(jsonPath("$.documents", hasSize(0)));
        }

        @Test
        void theDoctorCanChangeIt() throws Exception {
            UUID appointmentId = startedVisit();
            recommend(doctorId, appointmentId, "Rest").andExpect(status().isCreated());

            recommend(doctorId, appointmentId, "Rest and drink water")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.recommendation").value("Rest and drink water"));
            recommend(doctorId, appointmentId, " ")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.recommendation").value(nullValue()));
        }

        @Test
        void isRefusedForACancelledVisit() throws Exception {
            UUID cancelled = appointments.addAppointment(doctorId, clientId, Instant.now().minus(Duration.ofMinutes(5)),
                    "CANCELLED_BY_PATIENT");

            recommend(doctorId, cancelled, "Rest")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("This visit was cancelled, so it has no medical record"));
        }

        @Test
        void isRefusedBeforeTheVisitStarts() throws Exception {
            recommend(doctorId, upcomingVisit(), "Rest")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("You can fill in the medical record once the visit has started"));
        }

        @Test
        void onlyTheVisitsDoctorWritesIt() throws Exception {
            UUID appointmentId = startedVisit();

            recommend(clientId, appointmentId, "Rest").andExpect(status().isForbidden());
            recommend(someoneElse, appointmentId, "Rest").andExpect(status().isForbidden());

            recommend(doctorId, appointmentId, "Rest").andExpect(status().isCreated());
            recommend(clientId, appointmentId, "Changed").andExpect(status().isForbidden());
        }

        @Test
        void rejectsAnUnknownAppointment() throws Exception {
            recommend(doctorId, UUID.randomUUID(), "Rest").andExpect(status().isNotFound());
        }

        @Test
        void rejectsTooLongText() throws Exception {
            recommend(doctorId, startedVisit(), "a".repeat(4001))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.details", contains("recommendation: size must be between 0 and 4000")));
        }

        @Test
        void answersServiceUnavailableWhenTheAppointmentServiceIsDown() throws Exception {
            UUID appointmentId = startedVisit();
            appointments.setFailing(true);

            recommend(doctorId, appointmentId, "Rest").andExpect(status().isServiceUnavailable());
        }
    }

    @Nested
    class SavedMessage {

        @Autowired
        private AmqpAdmin amqpAdmin;

        @Autowired
        private RabbitTemplate rabbitTemplate;

        /** Stands in for sh-notification-service's queue. */
        private String queue;

        @BeforeEach
        void bindQueue() {
            // Named and kept until deleteQueue, unlike a server-named queue, which is exclusive to one channel.
            queue = "test.medical-record-saved." + UUID.randomUUID();
            amqpAdmin.declareQueue(new Queue(queue, false, false, false));
            amqpAdmin.declareBinding(BindingBuilder.bind(new Queue(queue))
                    .to(new TopicExchange(RabbitMqConfig.MEDICAL_RECORDS_EXCHANGE))
                    .with(RabbitMqConfig.MEDICAL_RECORD_SAVED_ROUTING_KEY));
        }

        @AfterEach
        void deleteQueue() {
            amqpAdmin.deleteQueue(queue);
        }

        @Test
        void isSentEachTimeTheDoctorSavesTheRecord() throws Exception {
            UUID appointmentId = startedVisit();
            String body = recommend(doctorId, appointmentId, "Rest").andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();
            String recordId = JsonPath.read(body, "$.id");

            // The whole record, as the API returned it.
            String sent = receive();
            assertThat(JsonPath.<String>read(sent, "$.id")).isEqualTo(recordId);
            assertThat(JsonPath.<String>read(sent, "$.appointmentId")).isEqualTo(appointmentId.toString());
            assertThat(JsonPath.<String>read(sent, "$.doctorId")).isEqualTo(doctorId.toString());
            assertThat(JsonPath.<String>read(sent, "$.clientId")).isEqualTo(clientId.toString());
            assertThat(JsonPath.<String>read(sent, "$.recommendation")).isEqualTo("Rest");
            assertThat(JsonPath.<List<?>>read(sent, "$.documents")).isEmpty();
            assertThat(JsonPath.<String>read(sent, "$.createdAt")).isNotBlank();
            assertThat(JsonPath.<String>read(sent, "$.updatedAt")).isNotBlank();

            recommend(doctorId, appointmentId, "Rest and drink water").andExpect(status().isOk());
            String changed = receive();
            assertThat(JsonPath.<String>read(changed, "$.id")).isEqualTo(recordId);
            assertThat(JsonPath.<String>read(changed, "$.recommendation")).isEqualTo("Rest and drink water");
        }

        @Test
        void includesTheRecordsDocuments() throws Exception {
            UUID appointmentId = startedVisit();
            attach(doctorId, appointmentId, pdf()).andExpect(status().isCreated());

            recommend(doctorId, appointmentId, "Rest").andExpect(status().isOk());

            String sent = receive();
            assertThat(JsonPath.<String>read(sent, "$.documents[0].fileName")).isEqualTo("blood-test.pdf");
            assertThat(JsonPath.<String>read(sent, "$.documents[0].contentType")).isEqualTo("application/pdf");
        }

        @Test
        void isNotSentWhenSavingFails() throws Exception {
            UUID appointmentId = startedVisit();

            recommend(clientId, appointmentId, "Rest").andExpect(status().isForbidden());

            assertThat(rabbitTemplate.receive(queue, 500)).isNull();
        }

        private String receive() {
            Message message = rabbitTemplate.receive(queue, 5000);
            assertThat(message).as("a saved record message").isNotNull();
            return new String(message.getBody(), StandardCharsets.UTF_8);
        }
    }

    @Nested
    class Reading {

        @Test
        void isForTheVisitsPatientAndDoctor() throws Exception {
            UUID appointmentId = startedVisit();
            recommend(doctorId, appointmentId, "Rest").andExpect(status().isCreated());
            attachedId(appointmentId);

            mvc.perform(get(RECORD_PATH, appointmentId).header(USER_ID_HEADER, clientId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.recommendation").value("Rest"))
                    .andExpect(jsonPath("$.documents[*].fileName", contains("blood-test.pdf")));
            mvc.perform(get(RECORD_PATH, appointmentId).header(USER_ID_HEADER, doctorId))
                    .andExpect(status().isOk());
            mvc.perform(get(RECORD_PATH, appointmentId).header(USER_ID_HEADER, someoneElse))
                    .andExpect(status().isForbidden());
        }

        @Test
        void isForThePatientsGuardiansToo() throws Exception {
            UUID appointmentId = startedVisit();
            recommend(doctorId, appointmentId, "Rest").andExpect(status().isCreated());
            UUID guardianId = UUID.randomUUID();
            appointments.addGuardian(appointmentId, guardianId);

            mvc.perform(get(RECORD_PATH, appointmentId).header(USER_ID_HEADER, guardianId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.recommendation").value("Rest"));
            recommend(guardianId, appointmentId, "Changed").andExpect(status().isForbidden());
        }

        /** Reading does not need sh-appointment-service. */
        @Test
        void worksWhileTheAppointmentServiceIsDown() throws Exception {
            UUID appointmentId = startedVisit();
            recommend(doctorId, appointmentId, "Rest").andExpect(status().isCreated());
            appointments.setFailing(true);

            mvc.perform(get(RECORD_PATH, appointmentId).header(USER_ID_HEADER, clientId))
                    .andExpect(status().isOk());
        }

        @Test
        void isNotFoundUntilTheDoctorWritesSomething() throws Exception {
            UUID appointmentId = startedVisit();

            mvc.perform(get(RECORD_PATH, appointmentId).header(USER_ID_HEADER, clientId))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Appointment " + appointmentId + " has no medical record yet"));
        }

        @Test
        void needsAnAccessToken() throws Exception {
            mvc.perform(get(RECORD_PATH, startedVisit())).andExpect(status().isUnauthorized());
        }
    }

    @Nested
    class Documents {

        @Test
        void theDoctorAttachesThemAndThePatientDownloadsThem() throws Exception {
            UUID appointmentId = startedVisit();

            ResultActions result = attach(doctorId, appointmentId, pdf())
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.fileName").value("blood-test.pdf"))
                    .andExpect(jsonPath("$.contentType").value("application/pdf"))
                    .andExpect(jsonPath("$.fileSize").value(PDF_CONTENT.length));
            String id = JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
            result.andExpect(header().string("Location",
                    "/api/v1/appointments/" + appointmentId + "/medical-record/documents/" + id));

            // The first document creates the record.
            mvc.perform(get(RECORD_PATH, appointmentId).header(USER_ID_HEADER, clientId))
                    .andExpect(jsonPath("$.recommendation").value(nullValue()))
                    .andExpect(jsonPath("$.documents[*].id", contains(id)));
            mvc.perform(get(DOCUMENT_PATH, appointmentId, id).header(USER_ID_HEADER, clientId))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType("application/pdf"))
                    .andExpect(header().string("Content-Disposition", containsString("blood-test.pdf")))
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(content().bytes(PDF_CONTENT));
            mvc.perform(get(DOCUMENT_PATH, appointmentId, id).header(USER_ID_HEADER, someoneElse))
                    .andExpect(status().isForbidden());
        }

        @Test
        void readsTheTypeFromTheFileNotFromTheBrowser() throws Exception {
            attach(doctorId, startedVisit(), new MockMultipartFile("file", "x-ray.bin", "application/pdf", PNG_CONTENT))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.contentType").value("image/png"));
        }

        @Test
        void rejectsOtherKindsOfFile() throws Exception {
            attach(doctorId, startedVisit(), new MockMultipartFile("file", "page.pdf", "application/pdf",
                    "<html>".getBytes(StandardCharsets.US_ASCII)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("The file must be a PDF, JPEG or PNG"));
        }

        @Test
        void onlyTheVisitsDoctorAttachesThemOnceItHasStarted() throws Exception {
            attach(doctorId, upcomingVisit(), pdf()).andExpect(status().isBadRequest());
            attach(clientId, startedVisit(), pdf()).andExpect(status().isForbidden());
        }

        @Test
        void onlyTheDoctorRemovesThem() throws Exception {
            UUID appointmentId = startedVisit();
            String id = attachedId(appointmentId);

            mvc.perform(delete(DOCUMENT_PATH, appointmentId, id).header(USER_ID_HEADER, clientId))
                    .andExpect(status().isForbidden());
            mvc.perform(delete(DOCUMENT_PATH, appointmentId, id).header(USER_ID_HEADER, doctorId))
                    .andExpect(status().isNoContent());

            mvc.perform(get(DOCUMENT_PATH, appointmentId, id).header(USER_ID_HEADER, clientId))
                    .andExpect(status().isNotFound());
            mvc.perform(get(RECORD_PATH, appointmentId).header(USER_ID_HEADER, clientId))
                    .andExpect(jsonPath("$.documents", hasSize(0)));
        }

        @Test
        void belongToTheirOwnVisit() throws Exception {
            String id = attachedId(startedVisit());
            UUID otherVisit = startedVisit();
            attachedId(otherVisit);

            mvc.perform(get(DOCUMENT_PATH, otherVisit, id).header(USER_ID_HEADER, clientId))
                    .andExpect(status().isNotFound());
        }
    }
}
