package kz.samat.smarthealth.clinicservice;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Stands in for sh-user-service, sh-doctor-service and sh-notification-service: answers with the active doctors
 * a test adds, and records the roles given and the notifications sent.
 */
public final class ServicesStub {

    private final HttpServer server;
    private final Map<String, String> doctors = new ConcurrentHashMap<>();
    /** Every doctor added, by id, also once removed: the internal lookup finds doctors whatever their status. */
    private final Map<String, String> allDoctors = new ConcurrentHashMap<>();
    private final List<String> roleRequests = new CopyOnWriteArrayList<>();
    private final List<String> notifications = new CopyOnWriteArrayList<>();
    private final Set<String> refusedUsers = ConcurrentHashMap.newKeySet();
    private volatile boolean failingUsers;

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
        String path = exchange.getRequestURI().getPath();
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        if (path.equals("/internal/v1/notifications")) {
            notifications.add(body);
            respond(exchange, 201, "{}");
        } else if (path.startsWith("/internal/v1/users/")) {
            if (failingUsers) {
                respond(exchange, 500, "{}");
                return;
            }
            if (refusedUsers.stream().anyMatch(id -> path.startsWith("/internal/v1/users/" + id + "/"))) {
                respond(exchange, 403, "{\"status\": 403}");
                return;
            }
            roleRequests.add(path + " " + body);
            respond(exchange, 200, "{}");
        } else if (path.equals("/internal/v1/doctors")) {
            String query = exchange.getRequestURI().getQuery();
            List<String> ids = query == null ? List.of() : Arrays.stream(query.split("&"))
                    .map(param -> param.substring(param.indexOf('=') + 1))
                    .flatMap(value -> Arrays.stream(value.split(",")))
                    .toList();
            respond(exchange, 200, ids.stream().map(allDoctors::get).filter(Objects::nonNull)
                    .collect(Collectors.joining(",", "[", "]")));
        } else if (doctors.containsKey(path)) {
            respond(exchange, 200, doctors.get(path));
        } else {
            respond(exchange, 404, "{\"status\": 404}");
        }
    }

    private static void respond(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    /** Adds an active cardiologist and dermatologist working 09:00 to 17:00, Monday to Friday. */
    public UUID addDoctor(String firstName, String lastName) {
        UUID id = UUID.randomUUID();
        String doctor = """
                {
                  "userId": "%s", "firstName": "%s", "lastName": "%s",
                  "specializations": [{"id": 5, "name": "Dermatologist"}, {"id": 3, "name": "Cardiologist"}],
                  "workingHours": {"start": "09:00", "end": "17:00"},
                  "daysOff": ["SATURDAY", "SUNDAY"], "status": "ACTIVE"
                }
                """.formatted(id, firstName, lastName);
        doctors.put("/api/v1/doctors/" + id, doctor);
        allDoctors.put(id.toString(), doctor);
        return id;
    }

    public void removeDoctor(UUID id) {
        doctors.remove("/api/v1/doctors/" + id);
    }

    public List<String> roleRequests() {
        return roleRequests;
    }

    public List<String> notifications() {
        return notifications;
    }

    /** sh-user-service refuses the user any role, as it does a patient under 18. */
    public void refuseRoles(UUID userId) {
        refusedUsers.add(userId.toString());
    }

    public void setFailingUsers(boolean failingUsers) {
        this.failingUsers = failingUsers;
    }

    public String uri() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    public void stop() {
        server.stop(0);
    }
}
