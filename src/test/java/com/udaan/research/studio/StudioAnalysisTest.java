package com.udaan.research.studio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StudioAnalysisTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final Analysis analysis = new Analysis(mapper);

    private ObjectNode tiktok(String author, String query, long views, String caption) {
        ObjectNode x = mapper.createObjectNode();
        x.put("webVideoUrl", "https://www.tiktok.com/@" + author + "/video/" + views);
        x.putObject("authorMeta").put("name", author);
        x.put("searchQuery", query);
        x.put("playCount", views);
        x.put("shareCount", views / 100);
        x.put("collectCount", views / 50);
        x.putObject("videoMeta").put("duration", 15);
        x.put("text", caption);
        return x;
    }

    @Test
    void scoresAreRelativeToTheSameSearchNotAcrossSearches() {
        ArrayNode items = mapper.createArrayNode();
        // big search: median 100,000
        for (long v : new long[]{100_000, 100_000, 100_000}) {
            items.add(tiktok("big" + v, "national", v, "x"));
        }
        items.add(tiktok("bigwin", "national", 300_000, "x"));
        // tiny local search: median 1,000
        for (long v : new long[]{1_000, 1_000, 1_000}) {
            items.add(tiktok("loc" + v, "local", v, "x"));
        }
        items.add(tiktok("locwin", "local", 5_000, "x"));
        List<ObjectNode> ranked = analysis.rankTikTok(items, List.of());
        // the 5,000-view local video beats the 300,000-view national one relative to its own search
        assertEquals("locwin", ranked.get(0).path("author").asText());
        assertEquals(5.0, ranked.get(0).path("score").asDouble(), 1e-9);
        assertEquals(0.02, ranked.get(0).path("saveRate").asDouble(), 1e-9);
    }

    @Test
    void excludedWordsMarkPostsOffTargetAndKeepThemOutOfWinners() {
        ArrayNode items = mapper.createArrayNode();
        items.add(tiktok("kenyagym", "q", 90_000, "Visit us in Nairobi, Kenya"));
        items.add(tiktok("a", "q", 1_000, "x"));
        items.add(tiktok("b", "q", 1_000, "x"));
        items.add(tiktok("c", "q", 5_000, "x"));
        List<ObjectNode> ranked = analysis.rankTikTok(items, List.of("kenya"));
        assertTrue(ranked.get(0).has("offTarget"));
        List<ObjectNode> winners = analysis.winners(ranked, 5, url -> true);
        assertEquals(1, winners.size());
        assertEquals("c", winners.get(0).path("author").asText());
    }

    @Test
    void winnersAreCappedPerAuthorAndLosersNeedRealViews() {
        ArrayNode items = mapper.createArrayNode();
        for (int i = 0; i < 4; i++) {
            items.add(tiktok("same", "q", 50_000 + i, "x"));
        }
        for (int i = 0; i < 4; i++) {
            items.add(tiktok("mid" + i, "q", 10_000, "x"));
        }
        items.add(tiktok("tiny", "q", 100, "x"));      // below 500 views: not a useful contrast
        items.add(tiktok("weak", "q", 2_000, "x"));
        List<ObjectNode> ranked = analysis.rankTikTok(items, List.of());
        List<ObjectNode> winners = analysis.winners(ranked, 5, url -> true);
        assertEquals(2, winners.size());                // max 2 from "same"
        List<ObjectNode> losers = analysis.losers(ranked, 5, url -> true, winners);
        assertEquals(1, losers.size());
        assertEquals("weak", losers.get(0).path("author").asText());
    }

    @Test
    void patternsCompareWinnersWithUnderPerformers() {
        ObjectNode w1 = breakdown("tutorial", true, "LADIES! DO THIS", 15);
        ObjectNode w2 = breakdown("tutorial", true, "Save this", 18);
        ObjectNode l1 = breakdown("montage", false, "", 40);
        ArrayNode rows = analysis.patterns(List.of(w1, w2), List.of(l1));
        JsonNode top = rows.get(0);
        assertTrue(top.path("difference").asLong() > 0);
        JsonNode tutorial = find(rows, "Format: tutorial");
        assertEquals(100, tutorial.path("winnersPct").asLong());
        assertEquals(0, tutorial.path("losersPct").asLong());
        JsonNode montage = find(rows, "Format: montage");
        assertEquals(-100, montage.path("difference").asLong());
    }

    @Test
    void breakdownInOtherLanguageIsFlagged() {
        ObjectNode raw = mapper.createObjectNode();
        raw.put("url", "u");
        raw.put("videoLanguage", "Somali");
        assertTrue(analysis.breakdown(raw, List.of("Nepali", "English")).has("offTarget"));
        raw.put("videoLanguage", "Nepali");
        assertFalse(analysis.breakdown(raw, List.of("Nepali", "English")).has("offTarget"));
    }

    @Test
    void videoShowingAForeignWebsiteOrExcludedWordIsFlagged() {
        ObjectNode raw = mapper.createObjectNode();
        raw.put("url", "u");
        raw.put("videoLanguage", "English");
        raw.put("cta", "Visit the gym at BBS Mall, call 0793788475, or visit www.boostfitness.co.ke");
        assertTrue(analysis.breakdown(raw, List.of("English"), List.of(), "NP").path("offTarget").asText().contains(".co.ke"));
        raw.put("cta", "Visit www.nebulagym.com.np");
        assertFalse(analysis.breakdown(raw, List.of("English"), List.of(), "NP").has("offTarget"));
        raw.put("summary", "A spin class in Nairobi");
        assertTrue(analysis.breakdown(raw, List.of("English"), List.of("nairobi"), "NP").has("offTarget"));
    }

    @Test
    void commentsSeparateLooksFromRealQuestions() {
        ArrayNode c = mapper.createArrayNode();
        for (String t : List.of("figure 👌", "gorgeous", "beautiful girl", "so hot", "nice look")) {
            c.add(comment("dance", t, 3));
        }
        for (String t : List.of("mero calf sano dekhinxa k garne hola", "Mam yo badhaunalai ho ki ghataunalai ho?",
                "what about chest", "fee kati ho?")) {
            c.add(comment("tutorial", t, 1));
        }
        ObjectNode r = analysis.comments(c);
        JsonNode dance = r.path("videos").get(0);
        JsonNode tutorial = r.path("videos").get(1);
        assertTrue(dance.path("verdict").asText().startsWith("warning"));
        assertTrue(tutorial.path("verdict").asText().startsWith("good"));
        assertTrue(r.path("questions").size() >= 3);
    }

    @Test
    void requestIsClampedAndNeedsKeywords() {
        ObjectNode n = mapper.createObjectNode();
        n.put("tiktokKeywords", "a, b,\n c, a");
        n.put("instagramHashtags", "#one, two");
        n.put("videosPerKeyword", 999);
        n.put("budgetUsd", 500);
        n.put("mode", "LIVE");
        StudioRequest r = StudioRequest.fromJson(n);
        assertEquals(List.of("a", "b", "c"), r.tiktokKeywords());
        assertEquals(List.of("one", "two"), r.instagramHashtags());
        assertEquals(40, r.videosPerKeyword());
        assertEquals(10.0, r.budgetUsd());
        assertEquals(StudioRequest.LIVE, r.mode());
        assertThrows(IllegalArgumentException.class, () -> StudioRequest.fromJson(mapper.createObjectNode()));
    }

    @Test
    void estimateMatchesListPrices() {
        ObjectNode n = mapper.createObjectNode();
        n.put("tiktokKeywords", "a,b,c,d");
        n.put("videosPerKeyword", 15);
        n.put("instagramHashtags", "x,y");
        n.put("reelsPerHashtag", 15);
        n.put("trendTerms", "t1,t2");
        n.put("winnersToAnalyse", 8);
        n.put("losersToAnalyse", 3);
        n.put("commentVideos", 5);
        n.put("commentsPerVideo", 30);
        ObjectNode e = Prices.estimate(StudioRequest.fromJson(n), mapper);
        // 60×0.0037 + 30×0.0026 + 2×0.006 + 11×0.03 + 150×0.00125
        assertEquals(0.222 + 0.078 + 0.012 + 0.33 + 0.1875, e.path("total").asDouble(), 0.002);
    }

    private ObjectNode breakdown(String format, boolean speech, String onScreen, int seconds) {
        ObjectNode b = mapper.createObjectNode();
        b.put("format", format);
        b.put("hookType", "problem");
        b.put("hookDelivery", "text overlay");
        b.put("hasSpeech", speech);
        b.put("hasMusic", true);
        b.put("onScreenText", onScreen);
        b.put("seconds", seconds);
        b.put("shots", 3);
        return b;
    }

    private ObjectNode comment(String video, String text, long likes) {
        ObjectNode c = mapper.createObjectNode();
        c.put("videoWebUrl", "https://www.tiktok.com/@x/video/" + video);
        c.put("text", text);
        c.put("diggCount", likes);
        return c;
    }

    private static JsonNode find(ArrayNode rows, String feature) {
        for (JsonNode r : rows) {
            if (feature.equals(r.path("feature").asText())) {
                return r;
            }
        }
        throw new AssertionError("missing " + feature);
    }
}
