package kz.samat.smarthealth.medicalrecordservice.controller;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import kz.samat.smarthealth.medicalrecordservice.AppointmentServiceStub;
import kz.samat.smarthealth.medicalrecordservice.DocumentAnalyzerStub;
import kz.samat.smarthealth.medicalrecordservice.TestcontainersConfig;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import static kz.samat.smarthealth.medicalrecordservice.controller.MedicalRecordController.USER_ID_HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class DocumentControllerTest {

    private static final String DOCUMENTS_PATH = "/api/v1/documents";
    private static final String DOCUMENT_PATH = DOCUMENTS_PATH + "/{id}";

    private static final AppointmentServiceStub appointments = AppointmentServiceStub.start();
    private static final DocumentAnalyzerStub analyzer = DocumentAnalyzerStub.start();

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
        registry.add("services.document-analyzer", analyzer::uri);
    }

    @AfterAll
    static void stopStubs() {
        appointments.stop();
        analyzer.stop();
    }

    @AfterEach
    void resetStubs() {
        appointments.setFailing(false);
        analyzer.setStatus(200);
    }

    private UUID visit() {
        return appointments.addAppointment(doctorId, clientId, Instant.now().plus(Duration.ofDays(1)));
    }

    private static MockMultipartFile pdf() {
        return new MockMultipartFile("files", "blood-test.pdf", "application/pdf", PDF_CONTENT);
    }

    private static MockMultipartFile png() {
        return new MockMultipartFile("files", "page-2.png", "image/png", PNG_CONTENT);
    }

    private ResultActions upload(UUID userId, MockMultipartHttpServletRequestBuilder request,
                                 MockMultipartFile... files) throws Exception {
        for (MockMultipartFile file : files) {
            request.file(file);
        }
        return mvc.perform(request.header(USER_ID_HEADER, userId));
    }

    private ResultActions upload(UUID userId, MockMultipartFile... files) throws Exception {
        return upload(userId, multipart(DOCUMENTS_PATH), files);
    }

    private String uploadedId(UUID userId, MockMultipartHttpServletRequestBuilder request) throws Exception {
        String body = upload(userId, request, pdf(), png()).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private String uploadedId(UUID userId) throws Exception {
        return uploadedId(userId, multipart(DOCUMENTS_PATH));
    }

    private ResultActions getDocument(UUID userId, String id) throws Exception {
        return mvc.perform(get(DOCUMENT_PATH, id).header(USER_ID_HEADER, userId));
    }

    private ResultActions analyze(UUID userId, String id) throws Exception {
        return mvc.perform(post(DOCUMENT_PATH + "/analysis", id).header(USER_ID_HEADER, userId));
    }

    private void awaitStatus(String id, String status) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                getDocument(clientId, id).andExpect(jsonPath("$.analysisStatus").value(status)));
    }

    @Nested
    class Upload {

        @Test
        void storesEveryFileAsAPageInOrder() throws Exception {
            String id = JsonPath.read(upload(clientId, pdf(), png())
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.ownerId").value(clientId.toString()))
                    .andExpect(jsonPath("$.appointmentId").value(nullValue()))
                    .andExpect(jsonPath("$.title").value("blood-test.pdf"))
                    .andExpect(jsonPath("$.analysisStatus").value("NOT_ANALYZED"))
                    .andExpect(jsonPath("$.createdAt").value(notNullValue()))
                    .andExpect(jsonPath("$.pages[*].pageNumber", contains(1, 2)))
                    .andExpect(jsonPath("$.pages[*].contentType", contains("application/pdf", "image/png")))
                    .andReturn().getResponse().getContentAsString(), "$.id");

            mvc.perform(get(DOCUMENT_PATH + "/pages/{pageNumber}", id, 2).header(USER_ID_HEADER, clientId))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "image/png"))
                    .andExpect(content().bytes(PNG_CONTENT));
            mvc.perform(get(DOCUMENT_PATH + "/pages/{pageNumber}", id, 3).header(USER_ID_HEADER, clientId))
                    .andExpect(status().isNotFound());
        }

        @Test
        void usesTheGivenTitle() throws Exception {
            upload(clientId, multipart(DOCUMENTS_PATH).param("title", "  Blood test, November  "), pdf())
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.title").value("Blood test, November"));
        }

        @Test
        void rejectsFilesOfOtherKinds() throws Exception {
            upload(clientId, pdf(), new MockMultipartFile("files", "notes.txt", "text/plain", "hello".getBytes()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Each file must be a PDF, JPEG or PNG"));
        }

        @Test
        void rejectsMoreThanTwentyPages() throws Exception {
            MockMultipartFile[] files = new MockMultipartFile[21];
            java.util.Arrays.fill(files, pdf());
            upload(clientId, files)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("A document can have at most 20 pages"));
        }

        @Test
        void listsTheUsersOwnDocumentsNewestFirst() throws Exception {
            String first = uploadedId(clientId);
            String second = uploadedId(clientId);
            uploadedId(someoneElse);

            mvc.perform(get(DOCUMENTS_PATH).header(USER_ID_HEADER, clientId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].id", contains(second, first)));
        }

        @Test
        void isPrivateToItsOwner() throws Exception {
            String id = uploadedId(clientId);

            getDocument(someoneElse, id).andExpect(status().isForbidden());
            mvc.perform(get(DOCUMENT_PATH + "/pages/1", id).header(USER_ID_HEADER, someoneElse))
                    .andExpect(status().isForbidden());
            getDocument(clientId, UUID.randomUUID().toString()).andExpect(status().isNotFound());
        }
    }

    @Nested
    class AttachedToAVisit {

        @Test
        void isSeenByTheVisitsPeople() throws Exception {
            UUID appointmentId = visit();
            UUID guardianId = UUID.randomUUID();
            appointments.addGuardian(appointmentId, guardianId);
            String id = uploadedId(clientId, multipart(DOCUMENTS_PATH).param("appointmentId", appointmentId.toString()));

            getDocument(doctorId, id)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.appointmentId").value(appointmentId.toString()));
            getDocument(guardianId, id).andExpect(status().isOk());
            getDocument(someoneElse, id).andExpect(status().isForbidden());
            mvc.perform(get(DOCUMENTS_PATH).param("appointmentId", appointmentId.toString())
                            .header(USER_ID_HEADER, doctorId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].id", contains(id)));
            mvc.perform(get(DOCUMENTS_PATH).param("appointmentId", appointmentId.toString())
                            .header(USER_ID_HEADER, someoneElse))
                    .andExpect(status().isForbidden());
        }

        @Test
        void onlyToAVisitTheUserCanSee() throws Exception {
            upload(someoneElse, multipart(DOCUMENTS_PATH).param("appointmentId", visit().toString()), pdf())
                    .andExpect(status().isForbidden());
            upload(clientId, multipart(DOCUMENTS_PATH).param("appointmentId", UUID.randomUUID().toString()), pdf())
                    .andExpect(status().isNotFound());
        }

        @Test
        void answersServiceUnavailableWhenTheAppointmentServiceIsDown() throws Exception {
            UUID appointmentId = visit();
            appointments.setFailing(true);

            upload(clientId, multipart(DOCUMENTS_PATH).param("appointmentId", appointmentId.toString()), pdf())
                    .andExpect(status().isServiceUnavailable());
        }
    }

    @Nested
    class Deletion {

        @Test
        void theOwnerDeletesTheDocumentWithItsPages() throws Exception {
            String id = uploadedId(clientId);

            mvc.perform(delete(DOCUMENT_PATH, id).header(USER_ID_HEADER, someoneElse)).andExpect(status().isForbidden());
            mvc.perform(delete(DOCUMENT_PATH, id).header(USER_ID_HEADER, clientId)).andExpect(status().isNoContent());

            getDocument(clientId, id).andExpect(status().isNotFound());
            mvc.perform(delete(DOCUMENT_PATH, id).header(USER_ID_HEADER, clientId)).andExpect(status().isNotFound());
        }

        @Test
        void theVisitsDoctorCannotDeleteAnAttachedDocument() throws Exception {
            String id = uploadedId(clientId, multipart(DOCUMENTS_PATH).param("appointmentId", visit().toString()));

            mvc.perform(delete(DOCUMENT_PATH, id).header(USER_ID_HEADER, doctorId)).andExpect(status().isForbidden());
        }
    }

    @Nested
    class Analysis {

        @Test
        void sendsEveryPageToTheAnalyzerAndStoresTheResult() throws Exception {
            String id = uploadedId(clientId);

            analyze(clientId, id)
                    .andExpect(status().isAccepted())
                    .andExpect(header().string("Location", DOCUMENTS_PATH + "/" + id))
                    .andExpect(jsonPath("$.analysisStatus").value("ANALYZING"))
                    .andExpect(jsonPath("$.analysisRequestedAt").value(notNullValue()));
            awaitStatus(id, "COMPLETED");

            assertThat(analyzer.lastFileCount()).isEqualTo(2);
            getDocument(clientId, id)
                    .andExpect(jsonPath("$.analyzedAt").value(notNullValue()))
                    .andExpect(jsonPath("$.analysis.documentType").value("Blood test"))
                    .andExpect(jsonPath("$.analysis.summary").value("Hemoglobin is below the reference range."))
                    .andExpect(jsonPath("$.analysis.findings", hasSize(1)))
                    .andExpect(jsonPath("$.analysis.findings[0].flag").value("LOW"));
        }

        @Test
        void isMarkedFailedWhenTheAnalyzerFails() throws Exception {
            String id = uploadedId(clientId);
            analyzer.setStatus(500);

            analyze(clientId, id).andExpect(status().isAccepted());
            awaitStatus(id, "FAILED");
            getDocument(clientId, id).andExpect(jsonPath("$.analysis").value(nullValue()));

            // The owner can ask again.
            analyzer.setStatus(200);
            analyze(clientId, id).andExpect(status().isAccepted());
            awaitStatus(id, "COMPLETED");
        }

        @Test
        void isMarkedFailedWhenTheAnalyzerCannotReadTheDocument() throws Exception {
            String id = uploadedId(clientId);
            analyzer.setStatus(422);
            int before = analyzer.requests();

            analyze(clientId, id).andExpect(status().isAccepted());
            awaitStatus(id, "FAILED");
            // A refused document is not sent again.
            assertThat(analyzer.requests()).isEqualTo(before + 1);
        }

        @Test
        void onlyTheOwnerAsksForIt() throws Exception {
            String id = uploadedId(clientId, multipart(DOCUMENTS_PATH).param("appointmentId", visit().toString()));

            analyze(doctorId, id).andExpect(status().isForbidden());
            analyze(someoneElse, id).andExpect(status().isForbidden());
            analyze(clientId, UUID.randomUUID().toString()).andExpect(status().isNotFound());
        }
    }
}
