package com.udaan.research.studio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Content-first analysis. Posts are scored only against the other posts found by the same search
 * (views ÷ median of that search), never against followers. Winners and losers are then compared
 * on what the AI saw in the videos, and comments show who is watching and what they ask.
 */
public final class Analysis {

    private static final Pattern QUESTION = Pattern.compile(
            "\\?|\\b(kasari|k garne|ke garne|kati|kaha|kahile|kun|hola|milxa|milcha|ho ki|how|what|which|where|when|can i|should i)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern JOIN = Pattern.compile(
            "\\b(join|admission|fee|fees|price|membership|location|address|timing|batch|contact|number|dm|inbox|kati ho|kaha ho)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern APPEARANCE = Pattern.compile(
            "\\b(figure|gorgeous|beautiful|sexy|hot|cute|nice look|looking good|beauty|handsome|baddie)\\b|😍|🥵|😘|💋",
            Pattern.CASE_INSENSITIVE);

    private final ObjectMapper mapper;

    public Analysis(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    // ---------------------------------------------------------------- posts

    /** TikTok search results → post records with a score relative to their own search. */
    public List<ObjectNode> rankTikTok(JsonNode items, List<String> excludeWords) {
        List<ObjectNode> posts = new ArrayList<>();
        for (JsonNode x : items) {
            if (x.hasNonNull("errorCode") || !x.hasNonNull("webVideoUrl")) {
                continue;
            }
            ObjectNode p = mapper.createObjectNode();
            p.put("platform", "tiktok");
            p.put("url", x.path("webVideoUrl").asText());
            p.put("author", x.path("authorMeta").path("name").asText());
            p.put("group", x.path("searchQuery").asText(x.path("input").asText("")));
            p.put("views", x.path("playCount").asLong());
            p.put("likes", x.path("diggCount").asLong());
            p.put("comments", x.path("commentCount").asLong());
            p.put("shares", x.path("shareCount").asLong());
            p.put("saves", x.path("collectCount").asLong());
            p.put("seconds", x.path("videoMeta").path("duration").asInt());
            p.put("posted", x.path("createTimeISO").asText("").replaceAll("T.*", ""));
            p.put("caption", x.path("text").asText(""));
            p.put("cover", x.path("videoMeta").path("coverUrl").asText(""));
            posts.add(p);
        }
        score(posts, excludeWords);
        return posts;
    }

    /** Instagram hashtag reels → post records scored within their hashtag. */
    public List<ObjectNode> rankInstagram(JsonNode items, List<String> excludeWords) {
        List<ObjectNode> posts = new ArrayList<>();
        for (JsonNode x : items) {
            if (x.hasNonNull("error") || !x.hasNonNull("url")) {
                continue;
            }
            ObjectNode p = mapper.createObjectNode();
            p.put("platform", "instagram");
            p.put("url", x.path("url").asText());
            p.put("author", x.path("ownerUsername").asText(""));
            String tag = x.path("inputUrl").asText("").replaceAll("/+$", "");
            p.put("group", "#" + tag.substring(tag.lastIndexOf('/') + 1));
            long plays = x.path("videoPlayCount").asLong(0);
            p.put("views", plays > 0 ? plays : Math.max(0, x.path("likesCount").asLong()));
            p.put("likes", Math.max(0, x.path("likesCount").asLong()));
            p.put("comments", x.path("commentsCount").asLong());
            p.put("seconds", (int) Math.round(x.path("videoDuration").asDouble()));
            p.put("posted", x.path("timestamp").asText("").replaceAll("T.*", ""));
            p.put("caption", x.path("caption").asText(""));
            posts.add(p);
        }
        score(posts, excludeWords);
        return posts;
    }

    private void score(List<ObjectNode> posts, List<String> excludeWords) {
        Map<String, List<Long>> byGroup = new HashMap<>();
        posts.forEach(p -> byGroup.computeIfAbsent(p.path("group").asText(), k -> new ArrayList<>()).add(p.path("views").asLong()));
        for (ObjectNode p : posts) {
            double median = median(byGroup.get(p.path("group").asText()));
            long views = p.path("views").asLong();
            p.put("score", median > 0 ? round2(views / median) : 0);
            p.put("shareRate", views > 0 ? round4((double) p.path("shares").asLong() / views) : 0);
            p.put("saveRate", views > 0 ? round4((double) p.path("saves").asLong() / views) : 0);
            String hay = (p.path("caption").asText() + " " + p.path("author").asText()).toLowerCase(Locale.ROOT);
            for (String w : excludeWords) {
                if (!w.isBlank() && hay.contains(w.toLowerCase(Locale.ROOT))) {
                    p.put("offTarget", "contains excluded word \"" + w + "\"");
                    break;
                }
            }
        }
        posts.sort(Comparator.comparingDouble((ObjectNode p) -> p.path("score").asDouble()).reversed());
    }

    /** Top-scoring posts (score ≥ 1.5), at most 2 per author. */
    public List<ObjectNode> winners(List<ObjectNode> ranked, int n, Predicate<String> canBreakDown) {
        return pick(ranked, n, 2, p -> p.path("score").asDouble() >= 1.5, canBreakDown, Set.of());
    }

    /** Clearly under-performing posts (score ≤ 0.75), 1 per author, for contrast. */
    public List<ObjectNode> losers(List<ObjectNode> ranked, int n, Predicate<String> canBreakDown, List<ObjectNode> winners) {
        List<ObjectNode> asc = new ArrayList<>(ranked);
        asc.sort(Comparator.comparingDouble(p -> p.path("score").asDouble()));
        Set<String> taken = new HashSet<>();
        winners.forEach(w -> taken.add(w.path("url").asText()));
        // Very low counts are often brand-new or dead accounts; contrast is more useful from real attempts.
        return pick(asc, n, 1, p -> p.path("score").asDouble() <= 0.75 && p.path("views").asLong() >= 500, canBreakDown, taken);
    }

    private static List<ObjectNode> pick(List<ObjectNode> ordered, int n, int perAuthor, Predicate<ObjectNode> ok,
                                         Predicate<String> canBreakDown, Set<String> exclude) {
        List<ObjectNode> out = new ArrayList<>();
        Map<String, Integer> authors = new HashMap<>();
        for (ObjectNode p : ordered) {
            if (out.size() >= n) {
                break;
            }
            String url = p.path("url").asText();
            String author = p.path("author").asText();
            if (p.has("offTarget") || exclude.contains(url) || !ok.test(p) || !canBreakDown.test(url)
                    || authors.getOrDefault(author, 0) >= perAuthor) {
                continue;
            }
            authors.merge(author, 1, Integer::sum);
            out.add(p);
        }
        return out;
    }

    // ------------------------------------------------------------ breakdowns

    private static final Pattern DOMAIN = Pattern.compile("\\b[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.(?:co\\.|com\\.)?([a-z]{2})\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Set<String> NOT_COUNTRIES = Set.of("io", "ai", "me", "tv", "co", "fm", "gg", "ly", "to", "so");

    /** Flattens one AI breakdown into the fields we compare. */
    public ObjectNode breakdown(JsonNode x, List<String> allowedLanguages) {
        return breakdown(x, allowedLanguages, List.of(), "");
    }

    /**
     * Flattens one AI breakdown and flags it off-target when its language isn't allowed, when what the
     * AI saw or heard mentions an excluded word, or when it shows a website of another country
     * (e.g. ".co.ke" while researching Nepal).
     */
    public ObjectNode breakdown(JsonNode x, List<String> allowedLanguages, List<String> excludeWords, String region) {
        ObjectNode b = mapper.createObjectNode();
        JsonNode hook = x.path("hook");
        b.put("url", x.path("url").asText());
        b.put("status", x.path("status").asText());
        b.put("language", x.path("videoLanguage").asText(""));
        b.put("hasSpeech", x.path("hasSpeech").asBoolean());
        b.put("hasMusic", x.path("hasMusic").asBoolean());
        b.put("hookText", hook.path("text").asText(""));
        b.put("hookType", hook.path("type").asText("other"));
        b.put("hookDelivery", hook.path("delivered_as").asText(""));
        b.put("hookSeconds", x.path("hookDurationSeconds").asDouble());
        b.put("format", x.path("format").asText("other"));
        b.put("tone", x.path("tone").asText(""));
        b.put("summary", x.path("summary").asText(""));
        b.put("onScreenText", x.path("onScreenText").asText(""));
        b.put("cta", x.path("cta").asText(""));
        b.put("soundRole", x.path("sound").path("role").asText(""));
        b.put("shots", x.path("shotCount").asInt());
        b.put("seconds", x.path("durationSeconds").asInt());
        b.put("audience", x.path("audience").asText(""));
        ArrayNode beats = b.putArray("structure");
        x.path("structure").forEach(s -> beats.add(s.path("beat").asText() + ": " + s.path("description").asText()));
        String lang = b.path("language").asText().toLowerCase(Locale.ROOT);
        String seen = String.join(" ", b.path("summary").asText(), b.path("cta").asText(), b.path("onScreenText").asText(),
                b.path("hookText").asText(), x.path("description").asText("")).toLowerCase(Locale.ROOT);
        if (!allowedLanguages.isEmpty() && !lang.isEmpty()
                && allowedLanguages.stream().noneMatch(a -> lang.contains(a.toLowerCase(Locale.ROOT)))) {
            b.put("offTarget", "video language is " + b.path("language").asText());
        } else {
            for (String w : excludeWords) {
                if (!w.isBlank() && seen.contains(w.toLowerCase(Locale.ROOT))) {
                    b.put("offTarget", "the video mentions \"" + w + "\"");
                    break;
                }
            }
        }
        if (!b.has("offTarget") && region != null && region.length() == 2) {
            java.util.regex.Matcher m = DOMAIN.matcher(b.path("cta").asText() + " " + b.path("onScreenText").asText());
            while (m.find()) {
                String cc = m.group(1).toLowerCase(Locale.ROOT);
                if (!cc.equalsIgnoreCase(region) && !NOT_COUNTRIES.contains(cc) && m.group().contains(".")) {
                    b.put("offTarget", "shows a website from another country (" + m.group() + ")");
                    break;
                }
            }
        }
        return b;
    }

    /**
     * Compares how often each content feature appears among winners vs losers. Features much more
     * common among winners are "what is working". (The AI's own "why it worked" text is not used: in
     * testing it praised failures too.)
     */
    public ArrayNode patterns(List<ObjectNode> winners, List<ObjectNode> losers) {
        Map<String, Predicate<ObjectNode>> features = new LinkedHashMap<>();
        Set<String> values = new HashSet<>();
        for (ObjectNode b : concat(winners, losers)) {
            values.add("Hook type: " + b.path("hookType").asText());
            values.add("Format: " + b.path("format").asText());
            values.add("Hook delivered as: " + b.path("hookDelivery").asText());
        }
        for (String v : values) {
            String[] kv = v.split(": ", 2);
            String field = switch (kv[0]) {
                case "Hook type" -> "hookType";
                case "Format" -> "format";
                default -> "hookDelivery";
            };
            if (!kv[1].isBlank() && !"other".equalsIgnoreCase(kv[1])) {
                features.put(v, b -> kv[1].equals(b.path(field).asText()));
            }
        }
        features.put("Spoken words / voiceover", b -> b.path("hasSpeech").asBoolean());
        features.put("Music-driven, no speech", b -> b.path("hasMusic").asBoolean() && !b.path("hasSpeech").asBoolean());
        features.put("Trending sound", b -> b.path("soundRole").asText().contains("trend"));
        features.put("Text on screen", b -> !b.path("onScreenText").asText().isBlank());
        features.put("Clear call to action", b -> !b.path("cta").asText().isBlank());
        features.put("Hook within 3 s", b -> b.path("hookSeconds").asDouble() > 0 && b.path("hookSeconds").asDouble() <= 3);
        features.put("Up to 20 s long", b -> b.path("seconds").asInt() > 0 && b.path("seconds").asInt() <= 20);
        features.put("21–45 s long", b -> b.path("seconds").asInt() > 20 && b.path("seconds").asInt() <= 45);
        features.put("Over 45 s long", b -> b.path("seconds").asInt() > 45);
        features.put("Single continuous shot", b -> b.path("shots").asInt() == 1);
        features.put("Montage (5+ shots)", b -> b.path("shots").asInt() >= 5);

        List<ObjectNode> rows = new ArrayList<>();
        for (Map.Entry<String, Predicate<ObjectNode>> f : features.entrySet()) {
            double w = share(winners, f.getValue());
            double l = share(losers, f.getValue());
            if (w == 0 && l == 0) {
                continue;
            }
            ObjectNode r = mapper.createObjectNode();
            r.put("feature", f.getKey());
            r.put("winnersPct", Math.round(w * 100));
            r.put("losersPct", Math.round(l * 100));
            r.put("difference", Math.round((w - l) * 100));
            rows.add(r);
        }
        rows.sort(Comparator.comparingLong((ObjectNode r) -> r.path("difference").asLong()).reversed());
        ArrayNode out = mapper.createArrayNode();
        rows.forEach(out::add);
        return out;
    }

    // -------------------------------------------------------------- comments

    /** Per-video audience signals and the most-liked questions across all videos. */
    public ObjectNode comments(JsonNode items) {
        Map<String, List<JsonNode>> byVideo = new LinkedHashMap<>();
        for (JsonNode c : items) {
            String url = c.path("videoWebUrl").asText(c.path("submittedVideoUrl").asText());
            if (!c.path("text").asText().isBlank()) {
                byVideo.computeIfAbsent(url, k -> new ArrayList<>()).add(c);
            }
        }
        ObjectNode out = mapper.createObjectNode();
        ArrayNode videos = out.putArray("videos");
        List<ObjectNode> questions = new ArrayList<>();
        for (Map.Entry<String, List<JsonNode>> e : byVideo.entrySet()) {
            int q = 0;
            int join = 0;
            int looks = 0;
            for (JsonNode c : e.getValue()) {
                String t = c.path("text").asText();
                boolean isQ = QUESTION.matcher(t).find() && !t.toLowerCase(Locale.ROOT).matches("^\\s*what an? .*[^?]$");
                q += isQ ? 1 : 0;
                join += JOIN.matcher(t).find() ? 1 : 0;
                looks += APPEARANCE.matcher(t).find() ? 1 : 0;
                if (isQ && t.length() >= 8) {
                    ObjectNode qq = mapper.createObjectNode();
                    qq.put("text", t.strip());
                    qq.put("likes", c.path("diggCount").asLong());
                    qq.put("url", e.getKey());
                    questions.add(qq);
                }
            }
            ObjectNode v = videos.addObject();
            v.put("url", e.getKey());
            v.put("total", e.getValue().size());
            v.put("questions", q);
            v.put("joinIntent", join);
            v.put("appearance", looks);
            String verdict;
            if (looks >= 3 && looks >= 2 * (q + join)) {
                verdict = "warning: most comments are about the person's looks; views may come from outside the target audience";
            } else if (q + join >= 3) {
                verdict = "good: viewers ask questions or show interest in joining";
            } else {
                verdict = "neutral: mostly short reactions";
            }
            v.put("verdict", verdict);
            ArrayNode top = v.putArray("topComments");
            e.getValue().stream().sorted(Comparator.comparingLong((JsonNode c) -> c.path("diggCount").asLong()).reversed())
                    .limit(8).forEach(c -> top.addObject().put("text", c.path("text").asText()).put("likes", c.path("diggCount").asLong()));
        }
        questions.sort(Comparator.comparingLong((ObjectNode q) -> q.path("likes").asLong()).reversed());
        ArrayNode qs = out.putArray("questions");
        Set<String> seen = new HashSet<>();
        for (ObjectNode q : questions) {
            if (qs.size() >= 15) {
                break;
            }
            if (seen.add(q.path("text").asText().toLowerCase(Locale.ROOT))) {
                qs.add(q);
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- trends

    public ArrayNode trends(JsonNode items) {
        ArrayNode out = mapper.createArrayNode();
        for (JsonNode x : items) {
            ObjectNode t = out.addObject();
            t.put("term", x.path("searchTerm").asText(x.path("inputUrlOrTerm").asText()));
            ArrayNode top = t.putArray("top");
            x.path("relatedQueries_top").forEach(q -> {
                if (top.size() < 10) {
                    top.addObject().put("query", q.path("query").asText()).put("value", q.path("formattedValue").asText());
                }
            });
            ArrayNode rising = t.putArray("rising");
            x.path("relatedQueries_rising").forEach(q -> {
                if (rising.size() < 10) {
                    rising.addObject().put("query", q.path("query").asText()).put("value", q.path("formattedValue").asText());
                }
            });
        }
        return out;
    }

    // ----------------------------------------------------------------- utils

    static double median(List<Long> values) {
        if (values == null || values.isEmpty()) {
            return 0;
        }
        List<Long> s = values.stream().sorted().toList();
        int m = s.size() / 2;
        return s.size() % 2 == 1 ? s.get(m) : (s.get(m - 1) + s.get(m)) / 2.0;
    }

    private static double share(List<ObjectNode> list, Predicate<ObjectNode> f) {
        return list.isEmpty() ? 0 : (double) list.stream().filter(f).count() / list.size();
    }

    private static List<ObjectNode> concat(List<ObjectNode> a, List<ObjectNode> b) {
        List<ObjectNode> all = new ArrayList<>(a);
        all.addAll(b);
        return all;
    }

    private static double round2(double v) {
        return Math.round(v * 100) / 100.0;
    }

    private static double round4(double v) {
        return Math.round(v * 10000) / 10000.0;
    }
}
