package kz.samat.smarthealth.medicalrecordservice;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Stands in for sh-document-analyzer: answers POST /api/v1/analyses with a fixed analysis, or with the status a test
 * sets, and remembers how many files the last request had.
 */
public final class DocumentAnalyzerStub {

    public static final String ANALYSIS = """
            {"documentType": "Blood test", "title": "Complete blood count", "documentDate": "2026-11-02",
             "language": "en", "summary": "Hemoglobin is below the reference range.",
             "findings": [{"name": "Hemoglobin", "value": "110", "unit": "g/L", "referenceRange": "120-160",
                           "flag": "LOW"}],
             "pageCount": 2, "model": "test-model"}
            """;

    private static final Pattern FILE_PART = Pattern.compile("name=\"files\"");

    private final HttpServer server;
    private volatile int status = 200;
    private volatile int lastFileCount;
    private volatile int requests;

    private DocumentAnalyzerStub(HttpServer server) {
        this.server = server;
    }

    public static DocumentAnalyzerStub start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            DocumentAnalyzerStub stub = new DocumentAnalyzerStub(server);
            server.createContext("/api/v1/analyses", stub::handle);
            server.start();
            return stub;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.ISO_8859_1);
        Matcher matcher = FILE_PART.matcher(body);
        int files = 0;
        while (matcher.find()) {
            files++;
        }
        lastFileCount = files;
        requests++;
        byte[] response = (status == 200 ? ANALYSIS : "{\"detail\": \"failed\"}").getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, response.length);
        exchange.getResponseBody().write(response);
        exchange.close();
    }

    /** 200 answers with the analysis; anything else with an error. */
    public void setStatus(int status) {
        this.status = status;
    }

    public int lastFileCount() {
        return lastFileCount;
    }

    public int requests() {
        return requests;
    }

    public String uri() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    public void stop() {
        server.stop(0);
    }
}
