package kz.samat.smarthealth.medicalrecordservice;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Stands in for sh-appointment-service: answers with the appointments a test adds, only to their doctor, patient
 * and the patient's guardians like the real service, and can be told to fail.
 */
public final class AppointmentServiceStub {

    private static final String APPOINTMENTS_PATH = "/api/v1/appointments/";

    private record Appointment(UUID doctorId, UUID clientId, String json, Set<String> guardians) {
    }

    private final HttpServer server;
    private final Map<String, Appointment> appointments = new ConcurrentHashMap<>();
    private volatile boolean failing;

    private AppointmentServiceStub(HttpServer server) {
        this.server = server;
    }

    public static AppointmentServiceStub start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            AppointmentServiceStub stub = new AppointmentServiceStub(server);
            server.createContext("/", stub::handle);
            server.start();
            return stub;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        Appointment appointment = appointments.get(exchange.getRequestURI().getPath());
        String userId = exchange.getRequestHeaders().getFirst("X-User-Id");
        if (failing) {
            respond(exchange, 500, "{\"status\": 500}");
        } else if (appointment == null) {
            respond(exchange, 404, "{\"status\": 404}");
        } else if (!appointment.doctorId().toString().equals(userId) && !appointment.clientId().toString().equals(userId)
                && !appointment.guardians().contains(userId)) {
            respond(exchange, 403, "{\"status\": 403}");
        } else {
            respond(exchange, 200, appointment.json());
        }
    }

    private static void respond(HttpExchange exchange, int status, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    /** Adds a booked Cardiologist appointment with Dr. Aigerim Nurlanova and returns its id. */
    public UUID addAppointment(UUID doctorId, UUID clientId, Instant startTime) {
        return addAppointment(doctorId, clientId, startTime, "BOOKED");
    }

    /** Adds a Cardiologist appointment with Dr. Aigerim Nurlanova in the status and returns its id. */
    public UUID addAppointment(UUID doctorId, UUID clientId, Instant startTime, String status) {
        UUID id = UUID.randomUUID();
        appointments.put(APPOINTMENTS_PATH + id, new Appointment(doctorId, clientId, """
                {
                  "id": "%s", "doctorId": "%s", "doctorName": "Aigerim Nurlanova", "clientId": "%s",
                  "clientName": "Dana Omarova", "specializationId": 1, "specializationName": "Cardiologist",
                  "startTime": "%s", "endTime": "%s", "notes": null, "status": "%s"
                }
                """.formatted(id, doctorId, clientId, startTime, startTime.plusSeconds(1800), status), ConcurrentHashMap.newKeySet()));
        return id;
    }

    /** Lets a guardian of the appointment's patient see it, as sh-appointment-service does. */
    public void addGuardian(UUID appointmentId, UUID guardianId) {
        appointments.get(APPOINTMENTS_PATH + appointmentId).guardians().add(guardianId.toString());
    }

    public void setFailing(boolean failing) {
        this.failing = failing;
    }

    public String uri() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    public void stop() {
        server.stop(0);
    }
}
