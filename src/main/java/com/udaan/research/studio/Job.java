package com.udaan.research.studio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

/**
 * One research run as the browser sees it: request, step-by-step progress, result. Every change is
 * written to {@code <dir>/<id>.json}, so finished runs survive a restart.
 */
public final class Job {

    private final ObjectMapper mapper;
    private final Path file;
    private final ObjectNode state;

    Job(String id, JsonNode request, ObjectNode estimate, ObjectMapper mapper, Path dir) {
        this.mapper = mapper;
        this.file = dir.resolve(id + ".json");
        this.state = mapper.createObjectNode();
        state.put("id", id);
        state.put("status", "queued");
        state.put("createdAt", Instant.now().toString());
        state.set("request", request);
        state.set("estimate", estimate);
        state.putArray("steps");
        state.put("billedUsd", 0.0);
    }

    private Job(ObjectNode loaded, ObjectMapper mapper, Path file) {
        this.mapper = mapper;
        this.file = file;
        this.state = loaded;
    }

    static Job load(Path file, ObjectMapper mapper) throws IOException {
        return new Job((ObjectNode) mapper.readTree(file.toFile()), mapper, file);
    }

    public String id() {
        return state.path("id").asText();
    }

    /** A copy safe to serialise while the pipeline keeps writing. */
    public synchronized ObjectNode snapshot() {
        return state.deepCopy();
    }

    public synchronized ObjectNode summary() {
        ObjectNode s = mapper.createObjectNode();
        for (String f : new String[]{"id", "status", "createdAt", "billedUsd"}) {
            s.set(f, state.get(f));
        }
        s.put("clientName", state.path("request").path("clientName").asText());
        s.put("mode", state.path("request").path("mode").asText());
        return s;
    }

    synchronized void status(String status) {
        state.put("status", status);
        save();
    }

    synchronized void fail(String message) {
        state.put("status", "failed");
        state.put("error", message);
        save();
    }

    /** Marks a step as running and returns its index. */
    synchronized int startStep(String name, String detail) {
        ArrayNode steps = (ArrayNode) state.get("steps");
        ObjectNode s = steps.addObject();
        s.put("name", name);
        s.put("status", "running");
        s.put("detail", detail);
        s.put("startedAt", System.currentTimeMillis());
        save();
        return steps.size() - 1;
    }

    synchronized void finishStep(int index, String status, String detail, double billedUsd) {
        ObjectNode s = (ObjectNode) state.get("steps").get(index);
        s.put("status", status);
        s.put("detail", detail);
        s.put("seconds", (System.currentTimeMillis() - s.path("startedAt").asLong()) / 1000.0);
        s.put("billedUsd", Prices.round(billedUsd));
        state.put("billedUsd", Prices.round(state.path("billedUsd").asDouble() + billedUsd));
        save();
    }

    synchronized void result(ObjectNode result) {
        state.set("result", result);
        save();
    }

    private void save() {
        try {
            mapper.writerWithDefaultPrettyPrinter().writeValue(file.toFile(), state);
        } catch (IOException e) {
            System.err.println("Could not save job " + id() + ": " + e.getMessage());
        }
    }

    static boolean isJobFile(Path p) {
        return p.getFileName().toString().endsWith(".json") && Files.isRegularFile(p);
    }
}
