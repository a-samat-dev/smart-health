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
import static kz.samat.smarthealth.feedbackservice.controller.FeedbackController.USER_ROLES_HEADER;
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
        registry.add("services.clinic-service", services::uri);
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

    /** Four stars and the text about the doctor. */
    private ResultActions leave(UUID authorId, UUID doctorId, String text) throws Exception {
        return rate(authorId, "doctorId", doctorId, 4, text);
    }

    /** Rates as a patient. */
    private ResultActions rate(UUID authorId, String about, UUID id, int rating, String text) throws Exception {
        return mvc.perform(post("/api/v1/feedbacks").header(USER_ID_HEADER, authorId).header(USER_ROLES_HEADER, "PATIENT")
                .contentType(APPLICATION_JSON)
                .content("""
                        {"%s": "%s", "rating": %d, "text": %s}
                        """.formatted(about, id, rating, text == null ? "null" : "\"" + text + "\"")));
    }

    private String leftFeedbackId(UUID authorId, UUID doctorId, String text) throws Exception {
        String body = leave(authorId, doctorId, text).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    @Nested
    class Writing {

        @Test
        void savesTheRatingAndReviewWithNames() throws Exception {
            UUID doctorId = newDoctor();
            UUID authorId = newPatient();

            ResultActions result = leave(authorId, doctorId, "  Listened carefully and explained everything.  ")
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.authorId").value(authorId.toString()))
                    .andExpect(jsonPath("$.authorName").value("Dana Omarova"))
                    .andExpect(jsonPath("$.doctorId").value(doctorId.toString()))
                    .andExpect(jsonPath("$.doctorName").value("Aigerim Nurlanova"))
                    .andExpect(jsonPath("$.text").value("Listened carefully and explained everything."))
                    .andExpect(jsonPath("$.rating").value(4))
                    .andExpect(jsonPath("$.clinicId").value(nullValue()))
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
        void administratorsCannotLeaveFeedback() throws Exception {
            UUID doctorId = newDoctor();
            UUID adminId = newPatient();

            mvc.perform(post("/api/v1/feedbacks").header(USER_ID_HEADER, adminId).header(USER_ROLES_HEADER, "ADMIN")
                            .contentType(APPLICATION_JSON).content("""
                                    {"doctorId": "%s", "rating": 1, "text": "Not great"}
                                    """.formatted(doctorId)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Administrators cannot leave feedback"));

            mvc.perform(get("/api/v1/doctors/{id}/feedbacks", doctorId)).andExpect(jsonPath("$.items", hasSize(0)));
        }

        @Test
        void onlyPatientsRate() throws Exception {
            UUID doctorId = newDoctor();
            String json = """
                    {"doctorId": "%s", "rating": 5}
                    """.formatted(doctorId);

            mvc.perform(post("/api/v1/feedbacks").header(USER_ID_HEADER, newDoctor()).header(USER_ROLES_HEADER, "DOCTOR")
                            .contentType(APPLICATION_JSON).content(json))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Only patients can leave feedback"));
            mvc.perform(post("/api/v1/feedbacks").header(USER_ID_HEADER, newPatient()).header(USER_ROLES_HEADER, "PATIENT")
                            .contentType(APPLICATION_JSON).content(json))
                    .andExpect(status().isCreated());
            mvc.perform(post("/api/v1/feedbacks").header(USER_ID_HEADER, newPatient()).header(USER_ROLES_HEADER, "CLINIC_ADMIN")
                            .contentType(APPLICATION_JSON).content(json))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Only patients can leave feedback"));
        }

        @Test
        void rejectsFeedbackAboutYourself() throws Exception {
            UUID doctorId = newDoctor();

            leave(doctorId, doctorId, "I am the best")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("You cannot leave feedback about yourself"));
        }

        @Test
        void aReviewIsOptionalButTheRatingIsNot() throws Exception {
            rate(newPatient(), "doctorId", newDoctor(), 0, null)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.rating").value(0))
                    .andExpect(jsonPath("$.text").value(nullValue()));
            rate(newPatient(), "doctorId", newDoctor(), 6, "   ")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.details", contains("rating: must be less than or equal to 5")));
            mvc.perform(post("/api/v1/feedbacks").header(USER_ID_HEADER, newPatient()).header(USER_ROLES_HEADER, "PATIENT")
                            .contentType(APPLICATION_JSON).content("{\"rating\": 3}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.details", contains("aboutOneThing: give either doctorId or clinicId")));
        }

        @Test
        void answersServiceUnavailableWhenTheDoctorServiceIsDown() throws Exception {
            UUID doctorId = newDoctor();
            services.setFailing(true);

            leave(newPatient(), doctorId, "Great").andExpect(status().isServiceUnavailable());
        }

        @Test
        void showsTheNamesTheirOwnersHaveNow() throws Exception {
            UUID doctorId = newDoctor();
            UUID authorId = newPatient();
            leftFeedbackId(authorId, doctorId, "Good");
            services.renameUser(doctorId, "Aigerim", "Sadykova");
            services.renameUser(authorId, "Dana", "Serikova");

            mvc.perform(get("/api/v1/doctors/{id}/feedbacks", doctorId))
                    .andExpect(jsonPath("$.items[0].doctorName").value("Aigerim Sadykova"))
                    .andExpect(jsonPath("$.items[0].authorName").value("Dana Serikova"));
        }

        @Test
        void showsFeedbackWithoutNamesWhileTheOtherServicesAreDown() throws Exception {
            UUID doctorId = newDoctor();
            leftFeedbackId(newPatient(), doctorId, "Good");
            services.setFailing(true);

            mvc.perform(get("/api/v1/doctors/{id}/feedbacks", doctorId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[0].text").value("Good"))
                    .andExpect(jsonPath("$.items[0].doctorName").value(nullValue()))
                    .andExpect(jsonPath("$.items[0].authorName").value(nullValue()));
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
                                    {"rating": 5, "text": "Very good, and on time"}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.rating").value(5))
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
                                    {"rating": 0, "text": "Terrible"}
                                    """))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("You can only change your own feedback"));
            mvc.perform(delete("/api/v1/feedbacks/{id}", id).header(USER_ID_HEADER, someoneElse))
                    .andExpect(status().isForbidden());
        }

        @Test
        void anAdministratorManagesAnyFeedback() throws Exception {
            UUID authorId = newPatient();
            String id = leftFeedbackId(authorId, newDoctor(), "Rude words");
            UUID admin = UUID.randomUUID();

            mvc.perform(get("/api/v1/users/{id}/feedbacks", authorId).header(USER_ID_HEADER, admin).header(USER_ROLES_HEADER, "ADMIN"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items", hasSize(1)));
            mvc.perform(put("/api/v1/feedbacks/{id}", id).header(USER_ID_HEADER, admin).header(USER_ROLES_HEADER, "ADMIN")
                            .contentType(APPLICATION_JSON).content("""
                                    {"rating": 4, "text": null}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.authorId").value(authorId.toString()));
            mvc.perform(delete("/api/v1/feedbacks/{id}", id).header(USER_ID_HEADER, admin).header(USER_ROLES_HEADER, "ADMIN"))
                    .andExpect(status().isNoContent());
        }
    }

    @Nested
    class Clinics {

        @Test
        void usersRateAnActiveClinicAndEveryoneReadsIt() throws Exception {
            UUID clinicId = services.addClinic("Sunrise Clinic", true, UUID.randomUUID());

            rate(newPatient(), "clinicId", clinicId, 5, "Clean and quick")
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.clinicName").value("Sunrise Clinic"))
                    .andExpect(jsonPath("$.doctorId").value(nullValue()));
            rate(newPatient(), "clinicId", clinicId, 2, null).andExpect(status().isCreated());

            mvc.perform(get("/api/v1/clinics/{id}/feedbacks", clinicId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalItems").value(2));
            mvc.perform(get("/api/v1/clinics/{id}/rating", clinicId))
                    .andExpect(jsonPath("$.average").value(3.5))
                    .andExpect(jsonPath("$.count").value(2));
        }

        @Test
        void refusesAnInactiveClinicAndOneYouManage() throws Exception {
            UUID admin = newPatient();
            UUID mine = services.addClinic("My Clinic", true, admin);

            rate(newPatient(), "clinicId", services.addClinic("Closed Clinic", false, UUID.randomUUID()), 5, null)
                    .andExpect(status().isNotFound());
            rate(newPatient(), "clinicId", UUID.randomUUID(), 5, null).andExpect(status().isNotFound());
            rate(admin, "clinicId", mine, 5, null)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("You cannot leave feedback about a clinic you manage"));
        }
    }

    @Nested
    class Ratings {

        @Test
        void averagesTheDoctorsRatingsLeavingOutFeedbackWithoutOne() throws Exception {
            UUID doctorId = newDoctor();
            mvc.perform(get("/api/v1/doctors/{id}/rating", doctorId))
                    .andExpect(jsonPath("$.average").value(nullValue()))
                    .andExpect(jsonPath("$.count").value(0));

            rate(newPatient(), "doctorId", doctorId, 5, null);
            rate(newPatient(), "doctorId", doctorId, 4, null);
            rate(newPatient(), "doctorId", doctorId, 4, null);

            mvc.perform(get("/api/v1/doctors/{id}/rating", doctorId))
                    .andExpect(jsonPath("$.average").value(4.3))
                    .andExpect(jsonPath("$.count").value(3));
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
