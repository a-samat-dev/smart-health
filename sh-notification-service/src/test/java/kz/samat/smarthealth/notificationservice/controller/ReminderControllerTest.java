package kz.samat.smarthealth.notificationservice.controller;

import java.time.Instant;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import kz.samat.smarthealth.notificationservice.TestcontainersConfig;
import kz.samat.smarthealth.notificationservice.model.dto.AppointmentDto;
import kz.samat.smarthealth.notificationservice.repository.NotificationRepository;
import kz.samat.smarthealth.notificationservice.service.AppointmentClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class ReminderControllerTest {

    @Autowired private MockMvc mvc;
    @Autowired private NotificationRepository repository;
    @MockitoBean private AppointmentClient appointments;

    private final UUID userId = UUID.randomUUID();
    private static final String PATH = "/api/v1/notifications/reminders";

    private String body(String title, String time, boolean repeated, UUID appointmentId) {
        return """
                {"title":"%s","message":"Walk outdoors","scheduledAt":"%s","timeZone":"Asia/Almaty",
                 "appointmentId":%s,"repeatUntil":%s,"repeatEveryDays":1}
                """.formatted(title, time, appointmentId == null ? "null" : "\"" + appointmentId + "\"",
                repeated ? "\"2032-01-03\"" : "null");
    }

    private ResultActions create(boolean repeated, UUID appointmentId) throws Exception {
        return mvc.perform(post(PATH).header("X-User-Id", userId).header("X-User-Roles", "PATIENT")
                .contentType(APPLICATION_JSON).content(body("Walk", "2032-01-01T10:00:00Z", repeated, appointmentId)));
    }

    @Test
    void listsFutureConfiguredNotificationsSeparatelyFromTheInboxAndDeletesThem() throws Exception {
        String json = create(false, null).andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].seriesId").value(nullValue())).andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(json, "$[0].id");
        mvc.perform(get(PATH).header("X-User-Id", userId).header("X-User-Roles", "PATIENT"))
                .andExpect(jsonPath("$.items", hasSize(1))).andExpect(jsonPath("$.items[0].scheduledAt").value("2032-01-01T10:00:00Z"));
        mvc.perform(get("/api/v1/notifications").header("X-User-Id", userId)).andExpect(jsonPath("$.items", hasSize(0)));
        mvc.perform(delete(PATH + "/" + id).header("X-User-Id", userId).header("X-User-Roles", "PATIENT"))
                .andExpect(status().isNoContent());
        assertThat(repository.findById(UUID.fromString(id)).orElseThrow().getCancelledAt()).isNotNull();
        mvc.perform(get(PATH).header("X-User-Id", userId).header("X-User-Roles", "PATIENT"))
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void editsOneOrTheRemainingSeriesAndPersistsTheChanges() throws Exception {
        String json = create(true, null).andExpect(jsonPath("$", hasSize(3))).andReturn().getResponse().getContentAsString();
        String first = JsonPath.read(json, "$[0].id");
        String second = JsonPath.read(json, "$[1].id");
        mvc.perform(put(PATH + "/" + first).header("X-User-Id", userId).header("X-User-Roles", "PATIENT")
                        .contentType(APPLICATION_JSON).content(body("Edited", "2032-01-01T12:00:00Z", false, null)))
                .andExpect(status().isBadRequest());
        mvc.perform(put(PATH + "/" + first).param("scope", "ONE").header("X-User-Id", userId).header("X-User-Roles", "PATIENT")
                        .contentType(APPLICATION_JSON).content(body("One only", "2032-01-01T12:00:00Z", false, null)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].seriesId").value(nullValue()));
        mvc.perform(put(PATH + "/" + second).param("scope", "SERIES").header("X-User-Id", userId).header("X-User-Roles", "PATIENT")
                        .contentType(APPLICATION_JSON).content(body("Remaining", "2032-01-02T13:00:00Z", false, null)))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
        assertThat(repository.findById(UUID.fromString(first)).orElseThrow().getTitle()).isEqualTo("One only");
        assertThat(repository.findById(UUID.fromString(second)).orElseThrow().getTitle()).isEqualTo("Remaining");
        mvc.perform(delete(PATH + "/" + second).param("scope", "SERIES").header("X-User-Id", userId).header("X-User-Roles", "PATIENT"))
                .andExpect(status().isNoContent());
        mvc.perform(get(PATH).header("X-User-Id", userId).header("X-User-Roles", "PATIENT"))
                .andExpect(jsonPath("$.items[*].title", contains("One only")));
    }

    @Test
    void linksToTheMedicalRecordAndFiltersByAppointment() throws Exception {
        UUID appointmentId = UUID.randomUUID();
        when(appointments.getAppointment(appointmentId, userId)).thenReturn(new AppointmentDto(appointmentId,
                UUID.randomUUID(), userId, Instant.now().minusSeconds(3600)));
        create(false, appointmentId).andExpect(jsonPath("$[0].link").value("/visits/" + appointmentId));
        create(false, null);
        mvc.perform(get(PATH).param("appointmentId", appointmentId.toString()).param("groupByAppointment", "true")
                        .header("X-User-Id", userId).header("X-User-Roles", "PATIENT"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].appointmentId").value(appointmentId.toString()));
    }

    @Test
    void enforcesRolesOwnershipAndAppointmentPatient() throws Exception {
        String json = create(false, null).andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(json, "$[0].id");
        mvc.perform(delete(PATH + "/" + id).header("X-User-Id", UUID.randomUUID()).header("X-User-Roles", "PATIENT"))
                .andExpect(status().isForbidden());
        mvc.perform(get(PATH).header("X-User-Id", userId).header("X-User-Roles", "ADMIN")).andExpect(status().isForbidden());
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        UUID appointmentId = UUID.randomUUID();
        when(appointments.getAppointment(appointmentId, userId)).thenReturn(new AppointmentDto(appointmentId,
                userId, UUID.randomUUID(), Instant.now()));
        create(false, appointmentId).andExpect(status().isForbidden());
    }

    @Test
    void rejectsInvalidTextPastDatesAndReversedRepeatRanges() throws Exception {
        mvc.perform(post(PATH).header("X-User-Id", userId).header("X-User-Roles", "PATIENT").contentType(APPLICATION_JSON)
                        .content(body("", "2032-01-01T10:00:00Z", false, null))).andExpect(status().isBadRequest());
        mvc.perform(post(PATH).header("X-User-Id", userId).header("X-User-Roles", "PATIENT").contentType(APPLICATION_JSON)
                        .content(body("Walk", "2020-01-01T10:00:00Z", false, null))).andExpect(status().isBadRequest());
        mvc.perform(post(PATH).header("X-User-Id", userId).header("X-User-Roles", "PATIENT").contentType(APPLICATION_JSON)
                        .content(body("Walk", "2032-01-05T10:00:00Z", true, null))).andExpect(status().isBadRequest());
    }
}
