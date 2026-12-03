package com.udaan.research.studio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.udaan.research.ApifyClient;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Where scraped data comes from: live Apify runs (cost money) or saved files (free, for demos and tests). */
public interface DataSource {

    /** Items returned by one Actor run, plus what it cost. */
    record Fetch(JsonNode items, double billedUsd, double seconds) {
    }

    Fetch run(String actor, ObjectNode input, int maxItems, double maxChargeUsd) throws IOException, InterruptedException;

    /** Whether the AI breakdown can be produced for this video URL (always true when live). */
    default boolean canBreakDown(String url) {
        return true;
    }

    /** Live: calls Apify and reports the billed cost. */
    final class Live implements DataSource {
        private final ApifyClient apify;

        public Live(ApifyClient apify) {
            this.apify = apify;
        }

        @Override
        public Fetch run(String actor, ObjectNode input, int maxItems, double maxChargeUsd)
                throws IOException, InterruptedException {
            ApifyClient.RunResult r = apify.runAndWait(actor, input, maxItems, maxChargeUsd, Duration.ofMinutes(10));
            if (!"SUCCEEDED".equals(r.status())) {
                throw new IOException(actor + " finished with status " + r.status() + " (run " + r.runId() + ")");
            }
            return new Fetch(r.items(), r.billedUsd(), r.runtimeSecs());
        }
    }

    /**
     * Replay: answers from files saved by an earlier run (default {@code research-output/nebula-gym}).
     * Video breakdowns and comments are filtered to the URLs asked for, like a real run.
     */
    final class Replay implements DataSource {
        private static final Map<String, List<String>> FILES = Map.of(
                Prices.TRENDS, List.of("s1_google_trends.json", "s1_google_trends_b.json"),
                Prices.TIKTOK, List.of("s2_tiktok_search.json"),
                Prices.INSTAGRAM, List.of("s2_instagram_reels.json"),
                Prices.BREAKDOWN, List.of("s3_video_breakdown.json"),
                Prices.COMMENTS, List.of("s4_comments.json"));

        private final Path dir;
        private final ObjectMapper mapper;
        private final Set<String> breakdownUrls = new HashSet<>();

        public Replay(Path dir, ObjectMapper mapper) throws IOException {
            this.dir = dir;
            this.mapper = mapper;
            for (JsonNode x : load(Prices.BREAKDOWN)) {
                breakdownUrls.add(x.path("url").asText());
            }
        }

        @Override
        public boolean canBreakDown(String url) {
            return breakdownUrls.contains(url);
        }

        @Override
        public Fetch run(String actor, ObjectNode input, int maxItems, double maxChargeUsd) throws IOException {
            ArrayNode all = load(actor);
            ArrayNode out = mapper.createArrayNode();
            Set<String> wanted = new HashSet<>();
            input.path("urls").forEach(u -> wanted.add(u.asText()));
            input.path("postURLs").forEach(u -> wanted.add(u.asText()));
            Set<String> terms = new HashSet<>();
            input.path("searchQueries").forEach(u -> terms.add(u.asText()));
            input.path("searchTerms").forEach(u -> terms.add(u.asText()));
            java.util.Map<String, Integer> perCount = new java.util.HashMap<>();
            Set<String> tags = new HashSet<>();
            input.path("hashtags").forEach(u -> tags.add("/tags/" + u.asText().toLowerCase()));
            for (JsonNode x : all) {
                String inputUrl = x.path("inputUrl").asText().toLowerCase().replaceAll("/+$", "");
                if (!tags.isEmpty() && tags.stream().noneMatch(inputUrl::endsWith)) {
                    continue;
                }
                String url = x.hasNonNull("videoWebUrl") ? x.path("videoWebUrl").asText() : x.path("url").asText();
                if (!wanted.isEmpty() && !wanted.contains(url)) {
                    continue;
                }
                String term = x.hasNonNull("searchQuery") ? x.path("searchQuery").asText() : x.path("searchTerm").asText(null);
                if (!terms.isEmpty() && term != null && !terms.contains(term)) {
                    continue;
                }
                int perGroup = input.path("resultsPerPage").asInt(input.path("resultsLimit").asInt(Integer.MAX_VALUE));
                String group = term != null ? term : inputUrl;
                if (perCount.merge(group, 1, Integer::sum) > perGroup) {
                    continue;
                }
                if (out.size() < maxItems) {
                    out.add(x);
                }
            }
            return new Fetch(out, 0, 0);
        }

        private ArrayNode load(String actor) throws IOException {
            ArrayNode all = mapper.createArrayNode();
            for (String f : FILES.getOrDefault(actor, List.of())) {
                Path p = dir.resolve(f);
                if (Files.exists(p)) {
                    JsonNode n = mapper.readTree(p.toFile());
                    if (n.isArray()) {
                        all.addAll((ArrayNode) n);
                    }
                }
            }
            return all;
        }
    }
}
