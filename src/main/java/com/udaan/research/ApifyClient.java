package com.udaan.research;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Minimal client for the Apify REST API (Apify has no official Java client).
 * The token is read from the {@code APIFY_TOKEN} environment variable and sent as a Bearer header,
 * never in the URL, so it does not end up in logs.
 */
public final class ApifyClient {

    private static final String BASE = "https://api.apify.com/v2/";
    /** Apify's synchronous endpoints give up after 300 s; wait a little longer than that. */
    private static final Duration TIMEOUT = Duration.ofSeconds(330);

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
    private final ObjectMapper mapper;
    private final String token;

    public ApifyClient(String token, ObjectMapper mapper) {
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("Set the APIFY_TOKEN environment variable to your Apify API token "
                    + "(Apify Console > Settings > API & Integrations).");
        }
        this.token = token.trim();
        this.mapper = mapper;
    }

    public static ApifyClient fromEnvironment(ObjectMapper mapper) {
        return new ApifyClient(System.getenv("APIFY_TOKEN"), mapper);
    }

    /**
     * Runs an Actor, waits for it to finish and returns its dataset items.
     *
     * @param actorId      e.g. {@code clockworks/tiktok-scraper}
     * @param maxItems     hard cap on returned (and, for pay-per-result Actors, charged) items
     * @param maxChargeUsd hard cap on what this run may cost
     */
    public JsonNode runSync(String actorId, JsonNode input, int maxItems, double maxChargeUsd)
            throws IOException, InterruptedException {
        URI uri = URI.create(BASE + "acts/" + actorId.replace('/', '~')
                + "/run-sync-get-dataset-items?format=json&clean=true"
                + "&maxItems=" + maxItems
                + "&maxTotalChargeUsd=" + maxChargeUsd);
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(TIMEOUT)
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(input), StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        int status = response.statusCode();
        if (status / 100 != 2) {
            String body = response.body();
            if (body.length() > 500) {
                body = body.substring(0, 500) + "...";
            }
            String hint = switch (status) {
                case 401 -> " (token wrong or revoked)";
                case 402 -> " (out of Apify credit)";
                case 408 -> " (run took over 300 s; scrape fewer videos)";
                default -> "";
            };
            throw new IOException("Apify returned HTTP " + status + hint + ": " + body);
        }
        JsonNode items = mapper.readTree(response.body());
        if (!items.isArray()) {
            throw new IOException("Expected a JSON array of dataset items, got: " + items.getNodeType());
        }
        return items;
    }

    /** Result of {@link #runAndWait}: the dataset items plus what Apify billed for the run. */
    public record RunResult(JsonNode items, String status, double billedUsd, double runtimeSecs, String runId) {
    }

    /**
     * Starts an Actor run, waits for it (no 300 s limit, unlike {@link #runSync}), then returns its
     * dataset items and the billed cost reported by Apify.
     */
    public RunResult runAndWait(String actorId, JsonNode input, int maxItems, double maxChargeUsd,
                                Duration maxWait) throws IOException, InterruptedException {
        JsonNode run = send("POST", "acts/" + actorId.replace('/', '~') + "/runs?maxItems=" + maxItems
                + "&maxTotalChargeUsd=" + Math.max(0.50, maxChargeUsd), mapper.writeValueAsString(input)).path("data");
        String runId = run.path("id").asText();
        long deadline = System.nanoTime() + maxWait.toNanos();
        while (!isFinished(run.path("status").asText())) {
            if (System.nanoTime() > deadline) {
                send("POST", "actor-runs/" + runId + "/abort", "");
                throw new IOException(actorId + " did not finish within " + maxWait.toSeconds() + " s (aborted)");
            }
            run = send("GET", "actor-runs/" + runId + "?waitForFinish=30", null).path("data");
        }
        String status = run.path("status").asText();
        JsonNode items = send("GET", "datasets/" + run.path("defaultDatasetId").asText()
                + "/items?format=json&clean=true", null);
        // The billed amount can settle a moment after the run ends.
        JsonNode finalRun = send("GET", "actor-runs/" + runId, null).path("data");
        return new RunResult(items.isArray() ? items : mapper.createArrayNode(), status,
                finalRun.path("usageTotalUsd").asDouble(0), finalRun.path("stats").path("runTimeSecs").asDouble(0), runId);
    }

    private static boolean isFinished(String status) {
        return switch (status) {
            case "SUCCEEDED", "FAILED", "ABORTED", "TIMED-OUT" -> true;
            default -> false;
        };
    }

    private JsonNode send(String method, String path, String body) throws IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(BASE + path))
                .timeout(Duration.ofSeconds(90))
                .header("Authorization", "Bearer " + token);
        if ("POST".equals(method)) {
            b.header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body == null ? "" : body, StandardCharsets.UTF_8));
        } else {
            b.GET();
        }
        HttpResponse<String> response = http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() / 100 != 2) {
            String text = response.body();
            throw new IOException("Apify " + method + " " + path.replaceAll("\\?.*", "") + " returned HTTP "
                    + response.statusCode() + ": " + (text.length() > 300 ? text.substring(0, 300) + "..." : text));
        }
        return mapper.readTree(response.body());
    }
}
