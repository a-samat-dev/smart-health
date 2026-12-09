package kz.samat.smarthealth.apigateway;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import kz.samat.smarthealth.apigateway.UpstreamStub.ReceivedRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs the gateway in front of a stub for each service and checks where requests go. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class GatewayRoutingTest {

    private static final UpstreamStub userService = UpstreamStub.start();
    private static final UpstreamStub doctorService = UpstreamStub.start();
    private static final UpstreamStub appointmentService = UpstreamStub.start();
    private static final UpstreamStub feedbackService = UpstreamStub.start();
    private static final UpstreamStub medicalRecordService = UpstreamStub.start();
    private static final UpstreamStub clinicService = UpstreamStub.start();
    private static final UpstreamStub notificationService = UpstreamStub.start();
    private static final UpstreamStub recommender = UpstreamStub.start();
    private static final UpstreamStub chatbot = UpstreamStub.start();

    private final HttpClient client = HttpClient.newHttpClient();
    private final String userId = UUID.randomUUID().toString();

    @Value("${local.server.port}")
    private int port;

    @Value("${jwt.issuer}")
    private String issuer;

    @DynamicPropertySource
    static void upstreams(DynamicPropertyRegistry registry) {
        registry.add("USER_SERVICE_URL", userService::uri);
        registry.add("DOCTOR_SERVICE_URL", doctorService::uri);
        registry.add("APPOINTMENT_SERVICE_URL", appointmentService::uri);
        registry.add("FEEDBACK_SERVICE_URL", feedbackService::uri);
        registry.add("MEDICAL_RECORD_SERVICE_URL", medicalRecordService::uri);
        registry.add("CLINIC_SERVICE_URL", clinicService::uri);
        registry.add("NOTIFICATION_SERVICE_URL", notificationService::uri);
        registry.add("DUMMY_APPOINTMENT_RECOMMENDER_URL", recommender::uri);
        registry.add("CHATBOT_SERVICE_URL", chatbot::uri);
    }

    @AfterAll
    static void stopStubs() {
        userService.stop();
        doctorService.stop();
        appointmentService.stop();
        feedbackService.stop();
        medicalRecordService.stop();
        clinicService.stop();
        notificationService.stop();
        recommender.stop();
        chatbot.stop();
    }

    @BeforeEach
    void clearStubs() {
        userService.clear();
        doctorService.clear();
        appointmentService.clear();
        feedbackService.clear();
        medicalRecordService.clear();
        clinicService.clear();
        notificationService.clear();
        recommender.clear();
        chatbot.clear();
    }

    @Test
    void sendsUserServicePathsToTheUserServiceWithoutThePrefix() throws Exception {
        String path = "/api/v1/users/" + userId;

        assertThat(send(authorized("/user-service" + path).GET()).statusCode()).isEqualTo(200);

        assertThat(userService.requests()).containsExactly(new ReceivedRequest("GET", path, userId));
        assertThat(doctorService.requests()).isEmpty();
    }

    @Test
    void sendsDoctorServicePathsToTheDoctorService() throws Exception {
        assertThat(send(authorized("/doctor-service/api/v1/doctors").POST(BodyPublishers.ofString("{}"))).statusCode()).isEqualTo(200);
        assertThat(send(authorized("/doctor-service/api/v1/specializations").GET()).statusCode()).isEqualTo(200);

        assertThat(doctorService.requests()).containsExactly(
                new ReceivedRequest("POST", "/api/v1/doctors", userId),
                new ReceivedRequest("GET", "/api/v1/specializations", userId));
        assertThat(userService.requests()).isEmpty();
    }

    @Test
    void sendsAppointmentServicePathsToTheAppointmentService() throws Exception {
        String path = "/api/v1/appointments/" + UUID.randomUUID();

        assertThat(send(authorized("/appointment-service" + path).DELETE()).statusCode()).isEqualTo(200);
        assertThat(send(authorized("/appointment-service/api/v1/slots").GET()).statusCode()).isEqualTo(200);

        assertThat(appointmentService.requests()).containsExactly(
                new ReceivedRequest("DELETE", path, userId),
                new ReceivedRequest("GET", "/api/v1/slots", userId));
    }

    /** Anyone can read a doctor's feedback; writing it, or listing your own, needs an access token. */
    @Test
    void letsAnyoneReadADoctorsFeedback() throws Exception {
        String doctorFeedback = "/api/v1/doctors/" + UUID.randomUUID() + "/feedbacks";

        assertThat(send(request("/feedback-service" + doctorFeedback).GET()).statusCode()).isEqualTo(200);
        assertThat(send(request("/feedback-service/api/v1/feedbacks").POST(BodyPublishers.ofString("{}"))).statusCode())
                .isEqualTo(401);
        assertThat(send(request("/feedback-service/api/v1/users/" + userId + "/feedbacks").GET()).statusCode())
                .isEqualTo(401);
        assertThat(send(authorized("/feedback-service/api/v1/feedbacks").POST(BodyPublishers.ofString("{}"))).statusCode())
                .isEqualTo(200);

        assertThat(feedbackService.requests()).containsExactly(
                new ReceivedRequest("GET", doctorFeedback, null),
                new ReceivedRequest("POST", "/api/v1/feedbacks", userId));
    }

    /** A patient's medical history is private: nothing in sh-medical-record-service is public. */
    @Test
    void requiresAnAccessTokenForMedicalRecords() throws Exception {
        String record = "/api/v1/appointments/" + UUID.randomUUID() + "/medical-record";

        assertThat(send(request("/medical-record-service" + record).GET()).statusCode()).isEqualTo(401);
        assertThat(send(authorized("/medical-record-service" + record).GET()).statusCode()).isEqualTo(200);

        assertThat(medicalRecordService.requests()).containsExactly(new ReceivedRequest("GET", record, userId));
    }

    /** Anyone can read reviews and ratings of doctors and clinics. */
    @Test
    void letsAnyoneReadReviewsAndRatings() throws Exception {
        String clinicId = UUID.randomUUID().toString();
        for (String path : List.of("/api/v1/clinics/" + clinicId + "/feedbacks", "/api/v1/clinics/" + clinicId + "/rating",
                "/api/v1/doctors/" + userId + "/rating")) {
            assertThat(send(request("/feedback-service" + path).GET()).statusCode()).isEqualTo(200);
        }
        assertThat(feedbackService.requests()).hasSize(3);
    }

    @Test
    void routesTheClinicAndNotificationServices() throws Exception {
        assertThat(send(request("/clinic-service/api/v1/clinics").GET()).statusCode()).isEqualTo(401);
        assertThat(send(authorized("/clinic-service/api/v1/clinics").GET()).statusCode()).isEqualTo(200);
        assertThat(send(authorized("/notification-service/api/v1/notifications").GET()).statusCode()).isEqualTo(200);

        assertThat(clinicService.requests()).containsExactly(new ReceivedRequest("GET", "/api/v1/clinics", userId));
        assertThat(notificationService.requests()).containsExactly(new ReceivedRequest("GET", "/api/v1/notifications", userId));
    }

    /** The assistant answers only signed-in users, and learns who they are from the gateway. */
    @Test
    void routesTheChatbotWithTheUsersIdentity() throws Exception {
        assertThat(send(request("/chatbot-service/api/v1/conversations").POST(BodyPublishers.noBody())).statusCode())
                .isEqualTo(401);
        assertThat(send(authorized("/chatbot-service/api/v1/conversations").POST(BodyPublishers.noBody())).statusCode())
                .isEqualTo(200);

        assertThat(chatbot.requests()).containsExactly(new ReceivedRequest("POST", "/api/v1/conversations", userId));
    }

    /** Anyone can start the dummy recommender's job; its other endpoints need a token like any service's. */
    @Test
    void letsAnyoneStartTheRecommendationJob() throws Exception {
        assertThat(send(request("/dummy-appointment-recommender/api/v1/runs").POST(BodyPublishers.noBody())).statusCode())
                .isEqualTo(200);
        assertThat(send(request("/dummy-appointment-recommender/docs").GET()).statusCode()).isEqualTo(401);

        assertThat(recommender.requests()).containsExactly(new ReceivedRequest("POST", "/api/v1/runs", null));
    }

    /** Services trust X-User-Roles to check, for example, that the caller is an admin. */
    @Test
    void passesTheTokensRolesAndDropsAnySentByTheClient() throws Exception {
        String token = TestTokens.accessToken(TestTokens.SIGNING_KEY, issuer, userId, Instant.now().plus(Duration.ofHours(1)),
                List.of("DOCTOR", "CLINIC_ADMIN"));

        send(request("/clinic-service/api/v1/clinics").header("Authorization", "Bearer " + token)
                .header("X-User-Roles", "ADMIN").GET());
        send(authorized("/clinic-service/api/v1/clinics").header("X-User-Roles", "ADMIN").GET());
        send(request("/feedback-service/api/v1/clinics/" + userId + "/rating").header("X-User-Roles", "ADMIN").GET());

        assertThat(clinicService.requests()).containsExactly(
                new ReceivedRequest("GET", "/api/v1/clinics", userId, "DOCTOR,CLINIC_ADMIN"),
                new ReceivedRequest("GET", "/api/v1/clinics", userId, null));
        assertThat(feedbackService.requests()).containsExactly(
                new ReceivedRequest("GET", "/api/v1/clinics/" + userId + "/rating", null, null));
    }

    @Test
    void requiresAnAccessTokenForTheNewServices() throws Exception {
        assertThat(send(request("/doctor-service/api/v1/doctors").GET()).statusCode()).isEqualTo(401);
        assertThat(send(request("/appointment-service/api/v1/appointments").GET()).statusCode()).isEqualTo(401);
        assertThat(doctorService.requests()).isEmpty();
        assertThat(appointmentService.requests()).isEmpty();
    }

    /** The services' internal endpoints trust their callers, so clients must not reach them. */
    @Test
    void refusesInternalEndpoints() throws Exception {
        HttpResponse<String> response = send(authorized("/user-service/internal/v1/users/" + userId + "/type")
                .PUT(BodyPublishers.ofString("{\"type\": \"DOCTOR\"}")));

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(send(authorized("/doctor-service/internal/anything").GET()).statusCode()).isEqualTo(403);
        assertThat(userService.requests()).isEmpty();
        assertThat(doctorService.requests()).isEmpty();
    }

    /** Service metrics are for Prometheus inside the cluster, not for signed-in clients. */
    @Test
    void refusesServiceActuatorEndpoints() throws Exception {
        assertThat(send(authorized("/user-service/actuator/prometheus").GET()).statusCode()).isEqualTo(403);
        assertThat(send(authorized("/doctor-service/actuator/env").GET()).statusCode()).isEqualTo(403);
        assertThat(userService.requests()).isEmpty();
        assertThat(doctorService.requests()).isEmpty();
    }

    @Test
    void doesNotRoutePathsWithoutAServiceName() throws Exception {
        assertThat(send(authorized("/api/v1/doctors").GET()).statusCode()).isEqualTo(404);
        assertThat(doctorService.requests()).isEmpty();
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json");
    }

    private HttpRequest.Builder authorized(String path) {
        String token = TestTokens.accessToken(issuer, userId, Instant.now().plus(Duration.ofHours(1)));
        return request(path).header("Authorization", "Bearer " + token);
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return client.send(request.build(), BodyHandlers.ofString());
    }
}
