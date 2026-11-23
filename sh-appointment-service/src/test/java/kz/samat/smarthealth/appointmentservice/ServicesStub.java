package kz.samat.smarthealth.appointmentservice;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Stands in for sh-doctor-service, sh-user-service and sh-clinic-service: answers with the doctors, users and
 * clinic hours a test adds, and can be told to fail.
 */
public final class ServicesStub {

    private static final String DOCTORS_PATH = "/api/v1/doctors/";
    private static final String USERS_PATH = "/internal/v1/users/";

    private final HttpServer server;
    private final Map<String, String> resources = new ConcurrentHashMap<>();
    private volatile boolean failing;

    private ServicesStub(HttpServer server) {
        this.server = server;
    }

    public static ServicesStub start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            ServicesStub stub = new ServicesStub(server);
            server.createContext("/", stub::handle);
            server.start();
            return stub;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        String body = resources.get(exchange.getRequestURI().getPath());
        if (failing) {
            respond(exchange, 500, "{\"status\": 500}");
        } else if (body == null) {
            respond(exchange, 404, "{\"status\": 404}");
        } else {
            respond(exchange, 200, body);
        }
    }

    private static void respond(HttpExchange exchange, int status, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    /** Adds an adult user with a new id and no guardians, and returns the id. */
    public UUID addUser(String firstName, String lastName) {
        return addUser(firstName, lastName, false);
    }

    /** Adds a user under 18 with a new id and no guardians yet, and returns the id. */
    public UUID addMinor(String firstName, String lastName) {
        return addUser(firstName, lastName, true);
    }

    /** Makes the user a guardian of the dependent, replacing any guardians they had. */
    public void setGuardian(UUID dependentId, UUID guardianId) {
        resources.put(USERS_PATH + dependentId + "/guardians", "[" + resources.get(USERS_PATH + guardianId) + "]");
    }

    private UUID addUser(String firstName, String lastName, boolean minor) {
        UUID id = UUID.randomUUID();
        resources.put(USERS_PATH + id, """
                {"id": "%s", "email": "%s@example.com", "firstName": "%s", "lastName": "%s", "type": "CLIENT", "minor": %s}
                """.formatted(id, id, firstName, lastName, minor));
        resources.put(USERS_PATH + id + "/guardians", "[]");
        return id;
    }

    /**
     * Adds a user who is a doctor with one specialization, working 09:00 to 12:00 in Almaty from Monday to
     * Friday, and returns their id.
     */
    public UUID addDoctor(String firstName, String lastName, int specializationId, String specializationName) {
        UUID id = addUser(firstName, lastName);
        resources.put(DOCTORS_PATH + id, """
                {
                  "userId": "%s", "firstName": "%s", "lastName": "%s", "licenseNumber": "KZ-%s",
                  "specializations": [{"id": %d, "name": "%s"}],
                  "workingHours": {"start": "09:00", "end": "12:00"},
                  "daysOff": ["SATURDAY", "SUNDAY"],
                  "timeZone": "Asia/Almaty"
                }
                """.formatted(id, firstName, lastName, id, specializationId, specializationName));
        return id;
    }

    /**
     * Has the doctor work at a new clinic from 14:00 to 18:00 in Almaty, Monday to Friday, and returns the
     * clinic's id. An inactive clinic is not taking appointments.
     */
    public UUID addClinic(UUID doctorId, String clinicName, boolean active) {
        UUID clinicId = UUID.randomUUID();
        resources.put("/internal/v1/clinics/" + clinicId + "/doctors/" + doctorId, """
                {
                  "clinicId": "%s", "clinicName": "%s", "clinicStatus": "%s", "doctorId": "%s",
                  "workingHours": {"start": "14:00", "end": "18:00"},
                  "daysOff": ["SATURDAY", "SUNDAY"], "timeZone": "Asia/Almaty"
                }
                """.formatted(clinicId, clinicName, active ? "ACTIVE" : "INACTIVE", doctorId));
        return clinicId;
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
