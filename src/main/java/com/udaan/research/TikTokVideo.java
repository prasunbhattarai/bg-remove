package com.udaan.research;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * One TikTok video as returned by the {@code clockworks/tiktok-scraper} Actor.
 * {@code sponsored} = paid partnership with a brand; {@code ad} = the account paid TikTok to boost it.
 */
public record TikTokVideo(
        String account,
        long followers,
        long views,
        long likes,
        long comments,
        long shares,
        long saves,
        int durationSec,
        String postedIso,
        String caption,
        String url,
        List<String> hashtags,
        boolean pinned,
        boolean sponsored,
        boolean ad,
        boolean slideshow) {

    /**
     * Parses one dataset item. Returns empty for items that are not videos: error items
     * (with {@code errorCode}) and "profile has no videos" notes, which carry no video URL.
     */
    public static Optional<TikTokVideo> fromJson(JsonNode n) {
        if (n.hasNonNull("errorCode") || !n.hasNonNull("webVideoUrl")) {
            return Optional.empty();
        }
        List<String> tags = new ArrayList<>();
        for (JsonNode tag : n.path("hashtags")) {
            String name = tag.path("name").asText("");
            if (!name.isBlank()) {
                tags.add(name.toLowerCase());
            }
        }
        return Optional.of(new TikTokVideo(
                n.path("authorMeta").path("name").asText(""),
                n.path("authorMeta").path("fans").asLong(0),
                n.path("playCount").asLong(0),
                n.path("diggCount").asLong(0),
                n.path("commentCount").asLong(0),
                n.path("shareCount").asLong(0),
                n.path("collectCount").asLong(0),
                n.path("videoMeta").path("duration").asInt(0),
                n.path("createTimeISO").asText(""),
                n.path("text").asText(""),
                n.path("webVideoUrl").asText(""),
                List.copyOf(tags),
                n.path("isPinned").asBoolean(false),
                n.path("isSponsored").asBoolean(false),
                n.path("isAd").asBoolean(false),
                n.path("isSlideshow").asBoolean(false)));
    }

    /** A short description of why an item was skipped, or null if it is a normal video. */
    public static String skipReason(JsonNode n) {
        if (n.hasNonNull("errorCode")) {
            return n.path("input").asText("?") + ": " + n.path("errorCode").asText() + " " + n.path("error").asText("");
        }
        if (!n.hasNonNull("webVideoUrl")) {
            String who = n.path("input").asText(n.path("authorMeta").path("name").asText("?"));
            return who + ": " + n.path("note").asText("no video in item");
        }
        return null;
    }
}
