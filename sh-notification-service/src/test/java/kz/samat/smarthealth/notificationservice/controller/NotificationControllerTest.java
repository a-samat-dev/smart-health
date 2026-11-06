package kz.samat.smarthealth.notificationservice.controller;

import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import kz.samat.smarthealth.notificationservice.TestcontainersConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static kz.samat.smarthealth.notificationservice.controller.NotificationController.USER_ID_HEADER;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class NotificationControllerTest {

    private final UUID userId = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;

    private ResultActions send(UUID to, String title) throws Exception {
        return mvc.perform(post("/internal/v1/notifications").contentType(APPLICATION_JSON).content("""
                {"userId": "%s", "type": "CLINIC_INVITATION", "title": "%s",
                 "message": "Sunrise Clinic invites you to join.", "link": "/clinics/123"}
                """.formatted(to, title)));
    }

    private String sent(UUID to, String title) throws Exception {
        return JsonPath.read(send(to, title).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    @Test
    void otherServicesSendThemAndTheUserListsThemNewestFirst() throws Exception {
        sent(userId, "First");
        sent(userId, "Second");
        sent(UUID.randomUUID(), "Someone else's");

        mvc.perform(get("/api/v1/notifications").header(USER_ID_HEADER, userId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].title", contains("Second", "First")))
                .andExpect(jsonPath("$.items[0].type").value("CLINIC_INVITATION"))
                .andExpect(jsonPath("$.items[0].link").value("/clinics/123"))
                .andExpect(jsonPath("$.items[0].read").value(false))
                .andExpect(jsonPath("$.unreadCount").value(2))
                .andExpect(jsonPath("$.totalItems").value(2));
    }

    @Test
    void theUserMarksThemRead() throws Exception {
        String first = sent(userId, "First");
        sent(userId, "Second");

        mvc.perform(patch("/api/v1/notifications/{id}", first).header(USER_ID_HEADER, userId)
                        .contentType(APPLICATION_JSON).content("{\"read\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));
        mvc.perform(get("/api/v1/notifications").param("unread", "true").header(USER_ID_HEADER, userId))
                .andExpect(jsonPath("$.items[*].title", contains("Second")))
                .andExpect(jsonPath("$.unreadCount").value(1));

        mvc.perform(patch("/api/v1/notifications").header(USER_ID_HEADER, userId)
                        .contentType(APPLICATION_JSON).content("{\"read\": true}"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/notifications").header(USER_ID_HEADER, userId))
                .andExpect(jsonPath("$.unreadCount").value(0))
                .andExpect(jsonPath("$.items", hasSize(2)));
    }

    @Test
    void nobodyElseCanChangeThem() throws Exception {
        String id = sent(userId, "Mine");

        mvc.perform(patch("/api/v1/notifications/{id}", id).header(USER_ID_HEADER, UUID.randomUUID())
                        .contentType(APPLICATION_JSON).content("{\"read\": true}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/notifications/{id}", UUID.randomUUID()).header(USER_ID_HEADER, userId)
                        .contentType(APPLICATION_JSON).content("{\"read\": true}"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/notifications")).andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsAnInvalidNotification() throws Exception {
        mvc.perform(post("/internal/v1/notifications").contentType(APPLICATION_JSON).content("""
                        {"userId": "%s", "type": "lower case", "title": "", "message": "Hi", "link": "https://evil.example"}
                        """.formatted(userId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details", hasSize(3)));
    }
}
