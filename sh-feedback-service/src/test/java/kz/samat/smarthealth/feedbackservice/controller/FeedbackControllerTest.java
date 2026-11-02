package kz.samat.smarthealth.feedbackservice.controller;

import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import kz.samat.smarthealth.feedbackservice.ServicesStub;
import kz.samat.smarthealth.feedbackservice.TestcontainersConfig;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static kz.samat.smarthealth.feedbackservice.controller.FeedbackController.USER_ID_HEADER;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class FeedbackControllerTest {

    private static final ServicesStub services = ServicesStub.start();

    @Autowired
    private MockMvc mvc;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        registry.add("services.user-service", services::uri);
        registry.add("services.doctor-service", services::uri);
    }

    @AfterAll
    static void stopStub() {
        services.stop();
    }

    @AfterEach
    void resetStub() {
        services.setFailing(false);
    }

    private UUID newDoctor() {
        return services.addDoctor("Aigerim", "Nurlanova", 1, "Cardiologist");
    }

    private UUID newPatient() {
        return services.addUser("Dana", "Omarova");
    }

    private ResultActions leave(UUID authorId, UUID doctorId, String text) throws Exception {
        return mvc.perform(post("/api/v1/feedbacks").header(USER_ID_HEADER, authorId).contentType(APPLICATION_JSON)
                .content("""
                        {"doctorId": "%s", "text": "%s"}
                        """.formatted(doctorId, text)));
    }

    private String leftFeedbackId(UUID authorId, UUID doctorId, String text) throws Exception {
        String body = leave(authorId, doctorId, text).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    @Nested
    class Writing {

        @Test
        void savesTheFeedbackWithNamesAndNoRating() throws Exception {
            UUID doctorId = newDoctor();
            UUID authorId = newPatient();

            ResultActions result = leave(authorId, doctorId, "  Listened carefully and explained everything.  ")
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.authorId").value(authorId.toString()))
                    .andExpect(jsonPath("$.authorName").value("Dana Omarova"))
                    .andExpect(jsonPath("$.doctorId").value(doctorId.toString()))
                    .andExpect(jsonPath("$.doctorName").value("Aigerim Nurlanova"))
                    .andExpect(jsonPath("$.text").value("Listened carefully and explained everything."))
                    .andExpect(jsonPath("$.rating").value(nullValue()))
                    .andExpect(jsonPath("$.createdAt").isNotEmpty())
                    .andExpect(jsonPath("$.updatedAt").isNotEmpty());

            String id = JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
            result.andExpect(header().string("Location", "/api/v1/feedbacks/" + id));
        }

        @Test
        void rejectsAnUnknownDoctor() throws Exception {
            leave(newPatient(), UUID.randomUUID(), "Great").andExpect(status().isNotFound());
        }

        @Test
        void rejectsFeedbackAboutYourself() throws Exception {
            UUID doctorId = newDoctor();

            leave(doctorId, doctorId, "I am the best")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("You cannot leave feedback about yourself"));
        }

        @Test
        void rejectsEmptyText() throws Exception {
            leave(newPatient(), newDoctor(), "   ")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.details", contains("text: must not be blank")));
        }

        @Test
        void answersServiceUnavailableWhenTheDoctorServiceIsDown() throws Exception {
            UUID doctorId = newDoctor();
            services.setFailing(true);

            leave(newPatient(), doctorId, "Great").andExpect(status().isServiceUnavailable());
        }
    }

    @Nested
    class ChangingAndDeleting {

        @Test
        void authorCanChangeTheText() throws Exception {
            UUID authorId = newPatient();
            String id = leftFeedbackId(authorId, newDoctor(), "Good");

            mvc.perform(put("/api/v1/feedbacks/{id}", id).header(USER_ID_HEADER, authorId).contentType(APPLICATION_JSON)
                            .content("""
                                    {"text": "Very good, and on time"}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.text").value("Very good, and on time"));
            mvc.perform(get("/api/v1/feedbacks/{id}", id).header(USER_ID_HEADER, authorId))
                    .andExpect(jsonPath("$.text").value("Very good, and on time"));
        }

        @Test
        void authorCanDeleteIt() throws Exception {
            UUID authorId = newPatient();
            String id = leftFeedbackId(authorId, newDoctor(), "Good");

            mvc.perform(delete("/api/v1/feedbacks/{id}", id).header(USER_ID_HEADER, authorId))
                    .andExpect(status().isNoContent());
            mvc.perform(get("/api/v1/feedbacks/{id}", id).header(USER_ID_HEADER, authorId))
                    .andExpect(status().isNotFound());
        }

        @Test
        void othersCannot() throws Exception {
            String id = leftFeedbackId(newPatient(), newDoctor(), "Good");
            UUID someoneElse = newPatient();

            mvc.perform(put("/api/v1/feedbacks/{id}", id).header(USER_ID_HEADER, someoneElse).contentType(APPLICATION_JSON)
                            .content("""
                                    {"text": "Terrible"}
                                    """))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("You can only change your own feedback"));
            mvc.perform(delete("/api/v1/feedbacks/{id}", id).header(USER_ID_HEADER, someoneElse))
                    .andExpect(status().isForbidden());
        }
    }

    @Nested
    class Lists {

        @Test
        void aDoctorsFeedbackIsPublicAndNewestFirst() throws Exception {
            UUID doctorId = newDoctor();
            leftFeedbackId(newPatient(), doctorId, "First");
            leftFeedbackId(newPatient(), doctorId, "Second");
            leftFeedbackId(newPatient(), newDoctor(), "About someone else");

            // No X-User-Id: the gateway lets anyone read a doctor's feedback.
            mvc.perform(get("/api/v1/doctors/{id}/feedbacks", doctorId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[*].text", contains("Second", "First")))
                    .andExpect(jsonPath("$.totalItems").value(2));
        }

        @Test
        void aUserListsTheFeedbackTheyWrote() throws Exception {
            UUID authorId = newPatient();
            leftFeedbackId(authorId, newDoctor(), "About the first doctor");
            leftFeedbackId(authorId, newDoctor(), "About the second doctor");
            leftFeedbackId(newPatient(), newDoctor(), "Someone else's");

            mvc.perform(get("/api/v1/users/{id}/feedbacks", authorId).header(USER_ID_HEADER, authorId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items", hasSize(2)))
                    .andExpect(jsonPath("$.items[*].text", contains("About the second doctor", "About the first doctor")));
        }

        @Test
        void nobodyElseCanListAUsersFeedback() throws Exception {
            mvc.perform(get("/api/v1/users/{id}/feedbacks", newPatient()).header(USER_ID_HEADER, newPatient()))
                    .andExpect(status().isForbidden());
        }

        @Test
        void pagesAreLimited() throws Exception {
            mvc.perform(get("/api/v1/doctors/{id}/feedbacks", newDoctor()).param("size", "500"))
                    .andExpect(status().isBadRequest());
        }
    }
}
