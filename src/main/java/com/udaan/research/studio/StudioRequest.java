package com.udaan.research.studio;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * What the user asks the studio to research: who the client is, what they want, and which
 * keywords / hashtags / search terms to look at. Every number is clamped so one run can't
 * spend more than a few dollars.
 */
public record StudioRequest(
        String clientName,
        String goal,
        String audience,
        String location,
        String trendsGeo,
        List<String> allowedLanguages,
        List<String> excludeWords,
        List<String> tiktokKeywords,
        List<String> instagramHashtags,
        List<String> trendTerms,
        int videosPerKeyword,
        int reelsPerHashtag,
        int winnersToAnalyse,
        int losersToAnalyse,
        int commentVideos,
        int commentsPerVideo,
        String mode,
        double budgetUsd) {

    public static final String LIVE = "live";
    public static final String REPLAY = "replay";

    public static StudioRequest fromJson(JsonNode n) {
        String mode = text(n, "mode", REPLAY).toLowerCase(Locale.ROOT);
        StudioRequest r = new StudioRequest(
                limit(text(n, "clientName", "Client"), 80),
                limit(text(n, "goal", ""), 600),
                limit(text(n, "audience", ""), 200),
                limit(text(n, "location", ""), 100),
                limit(text(n, "trendsGeo", "NP").toUpperCase(Locale.ROOT), 5),
                list(n.path("allowedLanguages"), 8, false),
                list(n.path("excludeWords"), 20, false),
                list(n.path("tiktokKeywords"), 8, false),
                list(n.path("instagramHashtags"), 6, true),
                list(n.path("trendTerms"), 5, false),
                clamp(n.path("videosPerKeyword").asInt(5), 5, 40),
                clamp(n.path("reelsPerHashtag").asInt(5), 0, 40),
                clamp(n.path("winnersToAnalyse").asInt(8), 0, 20),
                clamp(n.path("losersToAnalyse").asInt(3), 0, 8),
                clamp(n.path("commentVideos").asInt(6), 0, 10),
                clamp(n.path("commentsPerVideo").asInt(30), 10, 60),
                LIVE.equals(mode) ? LIVE : REPLAY,
                Math.min(Math.max(n.path("budgetUsd").asDouble(2.0), 0.5), 10.0));
        if (r.tiktokKeywords.isEmpty()) {
            throw new IllegalArgumentException("Give at least one TikTok search keyword.");
        }
        return r;
    }

    private static String text(JsonNode n, String field, String fallback) {
        String v = n.path(field).asText("").strip();
        return v.isEmpty() ? fallback : v;
    }

    private static String limit(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    /** Accepts a JSON array or a comma/newline separated string; trims, de-duplicates, caps the count. */
    private static List<String> list(JsonNode n, int max, boolean stripHash) {
        List<String> raw = new ArrayList<>();
        if (n.isArray()) {
            n.forEach(x -> raw.add(x.asText()));
        } else if (n.isTextual()) {
            raw.addAll(List.of(n.asText().split("[,\\n]")));
        }
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String s : raw) {
            String v = s.strip();
            if (stripHash && v.startsWith("#")) {
                v = v.substring(1);
            }
            if (!v.isEmpty() && v.length() <= 60) {
                out.add(v);
            }
        }
        return out.stream().limit(max).toList();
    }
}
