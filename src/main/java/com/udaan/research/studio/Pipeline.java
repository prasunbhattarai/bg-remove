package com.udaan.research.studio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Runs one research job:
 * <ol>
 *   <li>market signals (Google Trends), TikTok search and Instagram hashtags, in parallel;</li>
 *   <li>rank posts within their own search and pick winners + under-performers;</li>
 *   <li>AI watches the picked videos; comments are then read on the winners that are on-target;</li>
 *   <li>compare winners with under-performers; read audience signals;</li>
 *   <li>write "what's working / what to post".</li>
 * </ol>
 */
public final class Pipeline {

    private final ObjectMapper mapper;
    private final Analysis analysis;
    private final Suggestions suggestions;
    private final ExecutorService pool = Executors.newFixedThreadPool(4);

    public Pipeline(ObjectMapper mapper) {
        this.mapper = mapper;
        this.analysis = new Analysis(mapper);
        this.suggestions = new Suggestions(mapper);
    }

    public void run(Job job, StudioRequest r, DataSource source) {
        try {
            job.status("running");
            double cap = Math.max(0.5, r.budgetUsd());

            // ---- 1. collect (parallel)
            CompletableFuture<JsonNode> trends = async(() -> step(job, "Market signals (Google Trends)",
                    r.trendTerms().isEmpty() ? null : r.trendTerms().size() + " terms, region " + r.trendsGeo(), () -> {
                        ObjectNode in = mapper.createObjectNode();
                        r.trendTerms().forEach(in.putArray("searchTerms")::add);
                        in.put("geo", r.trendsGeo());
                        in.put("timeRange", "today 3-m");
                        in.put("isMultiple", false);
                        return source.run(Prices.TRENDS, in, r.trendTerms().size(), cap);
                    }, f -> f.items().size() + " terms with data"));
            CompletableFuture<JsonNode> tiktok = async(() -> step(job, "Find TikTok videos",
                    r.tiktokKeywords().size() + " searches × " + r.videosPerKeyword(), () -> {
                        ObjectNode in = mapper.createObjectNode();
                        r.tiktokKeywords().forEach(in.putArray("searchQueries")::add);
                        in.put("searchSection", "/video");
                        in.put("resultsPerPage", r.videosPerKeyword());
                        for (String f : List.of("shouldDownloadVideos", "shouldDownloadCovers", "shouldDownloadSubtitles",
                                "shouldDownloadAvatars", "shouldDownloadMusicCovers", "shouldDownloadSlideshowImages",
                                "scrapeRelatedVideos")) {
                            in.put(f, false);
                        }
                        return source.run(Prices.TIKTOK, in, r.tiktokKeywords().size() * r.videosPerKeyword(), cap);
                    }, f -> f.items().size() + " videos"));
            CompletableFuture<JsonNode> insta = async(() -> step(job, "Find Instagram reels",
                    r.instagramHashtags().isEmpty() || r.reelsPerHashtag() == 0 ? null
                            : r.instagramHashtags().size() + " hashtags × " + r.reelsPerHashtag(), () -> {
                        ObjectNode in = mapper.createObjectNode();
                        r.instagramHashtags().forEach(in.putArray("hashtags")::add);
                        in.put("resultsType", "reels");
                        in.put("resultsLimit", r.reelsPerHashtag());
                        return source.run(Prices.INSTAGRAM, in, r.instagramHashtags().size() * r.reelsPerHashtag(), cap);
                    }, f -> f.items().size() + " reels"));

            JsonNode tiktokItems = tiktok.join();
            if (tiktokItems == null || tiktokItems.isEmpty()) {
                throw new IllegalStateException("No TikTok videos found - check the keywords.");
            }

            // ---- 2. rank & select
            int sel = job.startStep("Rank & pick videos to watch", "");
            List<ObjectNode> posts = analysis.rankTikTok(tiktokItems, r.excludeWords());
            List<ObjectNode> winners = analysis.winners(posts, r.winnersToAnalyse(), source::canBreakDown);
            List<ObjectNode> losers = analysis.losers(posts, r.losersToAnalyse(), source::canBreakDown, winners);
            long offTarget = posts.stream().filter(p -> p.has("offTarget")).count();
            job.finishStep(sel, "done", posts.size() + " ranked, " + winners.size() + " winners + " + losers.size()
                    + " under-performers picked" + (offTarget > 0 ? ", " + offTarget + " excluded" : ""), 0);

            // ---- 3. AI watches the picked videos, then comments on the on-target winners
            List<ObjectNode> picked = new ArrayList<>(winners);
            picked.addAll(losers);
            JsonNode watchedItems = step(job, "AI watches the videos", picked.isEmpty() ? null : picked.size() + " videos", () -> {
                ObjectNode in = mapper.createObjectNode();
                picked.forEach(p -> in.withArray("urls").add(p.path("url").asText()));
                in.put("maxVideosPerSource", 1);
                in.put("accountSummary", false);
                in.put("outputLanguage", "English");
                in.put("includeTranscript", true);
                return source.run(Prices.BREAKDOWN, in, picked.size(), cap);
            }, f -> f.items().size() + " breakdowns");
            Map<String, ObjectNode> byUrl = new HashMap<>();
            if (watchedItems != null) {
                for (JsonNode x : watchedItems) {
                    if ("ok".equals(x.path("status").asText("ok"))) {
                        byUrl.put(x.path("url").asText(), analysis.breakdown(x, r.allowedLanguages(), r.excludeWords(), r.trendsGeo()));
                    }
                }
            }
            List<ObjectNode> forComments = winners.stream()
                    .filter(w -> byUrl.get(w.path("url").asText()) == null || !byUrl.get(w.path("url").asText()).has("offTarget"))
                    .limit(r.commentVideos()).toList();
            JsonNode commentItems = step(job, "Read comments", forComments.isEmpty() ? null
                    : forComments.size() + " on-target winners × " + r.commentsPerVideo(), () -> {
                ObjectNode in = mapper.createObjectNode();
                forComments.forEach(p -> in.withArray("postURLs").add(p.path("url").asText()));
                in.put("commentsPerPost", r.commentsPerVideo());
                in.put("maxRepliesPerComment", 0);
                return source.run(Prices.COMMENTS, in, forComments.size() * r.commentsPerVideo(), cap);
            }, f -> f.items().size() + " comments");

            // ---- 4. analyse
            int an = job.startStep("Compare winners with under-performers", "");
            ObjectNode commentReport = commentItems == null ? emptyComments() : analysis.comments(onTargetComments(commentItems, byUrl));
            Map<String, JsonNode> audienceByUrl = new HashMap<>();
            commentReport.path("videos").forEach(v -> audienceByUrl.put(v.path("url").asText(), v));
            ArrayNode winnersOut = attach(winners, byUrl, audienceByUrl);
            ArrayNode losersOut = attach(losers, byUrl, audienceByUrl);
            ArrayNode patterns = analysis.patterns(onTargetBreakdowns(winnersOut), onTargetBreakdowns(losersOut));
            ArrayNode trendReport = trends.join() == null ? mapper.createArrayNode() : analysis.trends(trends.join());
            JsonNode instaItems = insta.join();
            ArrayNode instaTop = mapper.createArrayNode();
            if (instaItems != null) {
                analysis.rankInstagram(instaItems, r.excludeWords()).stream().limit(8).forEach(instaTop::add);
            }
            job.finishStep(an, "done", patterns.size() + " content features compared", 0);

            // ---- 5. suggestions
            Suggestions.Evidence ev = new Suggestions.Evidence(r, trendReport, patterns, winnersOut, losersOut,
                    commentReport, instaTop);
            int sg = job.startStep("Write suggestions", "rules");
            ObjectNode advice = suggestions.byRules(ev);
            addCautions(advice, posts, winnersOut, losersOut, commentReport);
            job.finishStep(sg, "done", advice.path("ideas").size() + " ideas", 0);

            ObjectNode result = mapper.createObjectNode();
            ObjectNode counts = result.putObject("counts");
            counts.put("tiktokVideos", posts.size());
            counts.put("instagramReels", instaItems == null ? 0 : instaItems.size());
            counts.put("videosWatched", byUrl.size());
            counts.put("comments", commentItems == null ? 0 : commentItems.size());
            counts.put("excluded", offTarget);
            result.set("trends", trendReport);
            result.set("patterns", patterns);
            result.set("winners", winnersOut);
            result.set("losers", losersOut);
            result.set("comments", commentReport);
            result.set("instagramTop", instaTop);
            result.set("advice", advice);
            ArrayNode all = result.putArray("allTiktok");
            posts.forEach(all::add);
            job.result(result);
            job.status("done");
        } catch (Exception ex) {
            job.fail(shortMessage(ex));
        }
    }

    // ------------------------------------------------------------------ helpers

    @FunctionalInterface
    private interface Call {
        DataSource.Fetch get() throws Exception;
    }

    /** Runs one collection step and records it; a null detail means "skipped". */
    private JsonNode step(Job job, String name, String detail, Call call,
                          java.util.function.Function<DataSource.Fetch, String> describe) {
        if (detail == null) {
            int i = job.startStep(name, "");
            job.finishStep(i, "skipped", "not requested", 0);
            return null;
        }
        int i = job.startStep(name, detail);
        try {
            DataSource.Fetch f = call.get();
            job.finishStep(i, "done", describe.apply(f) + timing(f), f.billedUsd());
            return f.items();
        } catch (Exception ex) {
            job.finishStep(i, "failed", shortMessage(ex), 0);
            return null;
        }
    }

    private static String timing(DataSource.Fetch f) {
        return f.seconds() > 0 ? " (Apify run " + Math.round(f.seconds()) + " s)" : "";
    }

    private <T> CompletableFuture<T> async(java.util.function.Supplier<T> s) {
        return CompletableFuture.supplyAsync(s, pool);
    }

    private ArrayNode attach(List<ObjectNode> posts, Map<String, ObjectNode> breakdowns, Map<String, JsonNode> audience) {
        ArrayNode out = mapper.createArrayNode();
        for (ObjectNode p : posts) {
            ObjectNode c = p.deepCopy();
            ObjectNode b = breakdowns.get(p.path("url").asText());
            if (b != null) {
                c.set("breakdown", b);
            }
            JsonNode a = audience.get(p.path("url").asText());
            if (a != null) {
                c.set("audience", a);
            }
            out.add(c);
        }
        return out;
    }

    private static List<ObjectNode> onTargetBreakdowns(ArrayNode posts) {
        List<ObjectNode> out = new ArrayList<>();
        posts.forEach(p -> {
            JsonNode b = p.path("breakdown");
            if (b.isObject() && !b.has("offTarget")) {
                out.add((ObjectNode) b);
            }
        });
        return out;
    }

    private void addCautions(ObjectNode advice, List<ObjectNode> posts, ArrayNode winners, ArrayNode losers, ObjectNode comments) {
        ArrayNode c = advice.withArray("cautions");
        long off = 0;
        for (ArrayNode list : List.of(winners, losers)) {
            for (JsonNode p : list) {
                if (p.path("breakdown").has("offTarget")) {
                    off++;
                    c.add("Left out of the comparison: " + p.path("url").asText() + " (" + p.path("breakdown").path("offTarget").asText() + ")");
                }
            }
        }
        comments.path("videos").forEach(v -> {
            if (v.path("verdict").asText().startsWith("warning")) {
                c.add("Audience warning for " + v.path("url").asText() + ": " + v.path("verdict").asText().substring(9));
            }
        });
        if (winners.size() < 3) {
            c.add("Few winners found; results are thin. Try more or broader keywords.");
        }
        if (off == 0 && posts.stream().noneMatch(p -> p.has("offTarget"))) {
            c.add("No off-target filter matched. Check the top videos are from your market.");
        }
    }

    /** Comments on videos the AI found to be off-target (other country / language) would mislead the audience analysis. */
    private ArrayNode onTargetComments(JsonNode comments, Map<String, ObjectNode> breakdowns) {
        ArrayNode out = mapper.createArrayNode();
        for (JsonNode c : comments) {
            ObjectNode b = breakdowns.get(c.path("videoWebUrl").asText(c.path("submittedVideoUrl").asText()));
            if (b == null || !b.has("offTarget")) {
                out.add(c);
            }
        }
        return out;
    }

    private ObjectNode emptyComments() {
        ObjectNode o = mapper.createObjectNode();
        o.putArray("videos");
        o.putArray("questions");
        return o;
    }

    static String shortMessage(Throwable ex) {
        Throwable t = ex;
        while (t.getCause() != null && t.getMessage() == null) {
            t = t.getCause();
        }
        String m = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
        return m.length() > 300 ? m.substring(0, 300) + "..." : m;
    }
}
