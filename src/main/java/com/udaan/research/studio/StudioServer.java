package com.udaan.research.studio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.udaan.research.ApifyClient;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

/**
 * Content Research Studio: a local web page where you describe the client and what they want, and
 * the server runs the research pipeline and shows the result.
 * <pre>
 *   $env:APIFY_TOKEN = "..."            # live mode only
 *   .\mvnw -q compile exec:java "-Dexec.mainClass=com.udaan.research.studio.StudioServer"
 *   open http://localhost:8090
 * </pre>
 * Options (system properties): {@code -Dstudio.port=8090}, {@code -Dstudio.dir=research-output/studio},
 * {@code -Dstudio.replayDir=research-output/nebula-gym}. Binds to localhost only.
 */
public final class StudioServer {

    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, Job> jobs = new ConcurrentHashMap<>();
    private final ExecutorService runner = Executors.newFixedThreadPool(2);
    private final Pipeline pipeline = new Pipeline(mapper);
    private final Path jobsDir;
    private final Path replayDir;

    StudioServer(Path jobsDir, Path replayDir) throws IOException {
        this.jobsDir = jobsDir;
        this.replayDir = replayDir;
        Files.createDirectories(jobsDir);
        try (Stream<Path> files = Files.list(jobsDir)) {
            for (Path p : files.filter(Job::isJobFile).toList()) {
                try {
                    Job j = Job.load(p, mapper);
                    jobs.put(j.id(), j);
                } catch (IOException e) {
                    System.err.println("Skipping unreadable job file " + p + ": " + e.getMessage());
                }
            }
        }
    }

    public static void main(String[] args) throws Exception {
        int port = Integer.getInteger("studio.port", 8090);
        StudioServer studio = new StudioServer(Path.of(System.getProperty("studio.dir", "research-output/studio")),
                Path.of(System.getProperty("studio.replayDir", "research-output/nebula-gym")));
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
        server.createContext("/", studio::handle);
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();
        System.out.println("Content Research Studio: http://localhost:" + port);
        System.out.println("  Apify token: " + (blank(System.getenv("APIFY_TOKEN")) ? "not set (replay mode only)" : "set"));
    }

    private void handle(HttpExchange ex) throws IOException {
        try {
            String path = ex.getRequestURI().getPath();
            String method = ex.getRequestMethod();
            if ("GET".equals(method) && (path.equals("/") || path.equals("/index.html"))) {
                sendPage(ex);
            } else if ("GET".equals(method) && path.equals("/api/status")) {
                ObjectNode s = mapper.createObjectNode();
                s.put("apifyToken", !blank(System.getenv("APIFY_TOKEN")));
                s.put("replayDataAvailable", Files.exists(replayDir.resolve("s2_tiktok_search.json")));
                s.put("replayDir", replayDir.toString());
                sendJson(ex, 200, s);
            } else if ("POST".equals(method) && path.equals("/api/estimate")) {
                sendJson(ex, 200, Prices.estimate(StudioRequest.fromJson(readBody(ex)), mapper));
            } else if ("POST".equals(method) && path.equals("/api/jobs")) {
                startJob(ex);
            } else if ("GET".equals(method) && path.equals("/api/jobs")) {
                ArrayNode list = mapper.createArrayNode();
                jobs.values().stream().map(Job::summary)
                        .sorted(Comparator.comparing((ObjectNode s) -> s.path("createdAt").asText()).reversed())
                        .forEach(list::add);
                sendJson(ex, 200, list);
            } else if ("GET".equals(method) && path.startsWith("/api/jobs/")) {
                Job j = jobs.get(path.substring("/api/jobs/".length()));
                if (j == null) {
                    sendJson(ex, 404, error("No such job"));
                } else {
                    sendJson(ex, 200, j.snapshot());
                }
            } else {
                sendJson(ex, 404, error("Not found"));
            }
        } catch (IllegalArgumentException e) {
            sendJson(ex, 400, error(e.getMessage()));
        } catch (Exception e) {
            sendJson(ex, 500, error(Pipeline.shortMessage(e)));
        } finally {
            ex.close();
        }
    }

    private void startJob(HttpExchange ex) throws IOException {
        JsonNode body = readBody(ex);
        StudioRequest r = StudioRequest.fromJson(body);
        ObjectNode estimate = Prices.estimate(r, mapper);
        DataSource source;
        if (StudioRequest.LIVE.equals(r.mode())) {
            if (blank(System.getenv("APIFY_TOKEN"))) {
                throw new IllegalArgumentException("Live mode needs the APIFY_TOKEN environment variable on the server.");
            }
            if (estimate.path("total").asDouble() > r.budgetUsd()) {
                throw new IllegalArgumentException(String.format(
                        "Estimated cost $%.2f is over your budget of $%.2f. Lower the numbers or raise the budget.",
                        estimate.path("total").asDouble(), r.budgetUsd()));
            }
            source = new DataSource.Live(ApifyClient.fromEnvironment(mapper));
        } else {
            if (!Files.exists(replayDir.resolve("s2_tiktok_search.json"))) {
                throw new IllegalArgumentException("No saved data in " + replayDir + " for replay mode.");
            }
            source = new DataSource.Replay(replayDir, mapper);
        }
        String id = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
                + "-" + UUID.randomUUID().toString().substring(0, 6);
        Job job = new Job(id, mapper.valueToTree(body), estimate, mapper, jobsDir);
        jobs.put(id, job);
        runner.submit(() -> pipeline.run(job, r, source));
        ObjectNode resp = mapper.createObjectNode();
        resp.put("id", id);
        resp.set("estimate", estimate);
        sendJson(ex, 202, resp);
    }

    private JsonNode readBody(HttpExchange ex) throws IOException {
        try (InputStream in = ex.getRequestBody()) {
            byte[] bytes = in.readNBytes(64 * 1024);
            return bytes.length == 0 ? mapper.createObjectNode() : mapper.readTree(bytes);
        }
    }

    private void sendPage(HttpExchange ex) throws IOException {
        byte[] page;
        try (InputStream in = StudioServer.class.getResourceAsStream("/static/studio.html")) {
            page = in.readAllBytes();
        }
        ex.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        ex.getResponseHeaders().set("Content-Security-Policy",
                "default-src 'self'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src https: data:; connect-src 'self'");
        ex.sendResponseHeaders(200, page.length);
        ex.getResponseBody().write(page);
    }

    private void sendJson(HttpExchange ex, int status, JsonNode body) throws IOException {
        byte[] bytes = mapper.writeValueAsString(body).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
    }

    private ObjectNode error(String message) {
        ObjectNode e = mapper.createObjectNode();
        e.put("error", message == null ? "error" : message);
        return e;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
