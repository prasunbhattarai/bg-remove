package com.udaan.research;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.udaan.research.OutlierAnalysis.AccountSummary;
import com.udaan.research.OutlierAnalysis.ScoredVideo;

import java.io.IOException;
import java.io.PrintStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Scrapes competitors' TikTok videos with Apify and ranks which ones beat their account's normal.
 * <pre>
 *   # live run (costs Apify credit; needs APIFY_TOKEN)
 *   mvnw -q compile exec:java "-Dexec.args=--profiles=gym1,gym2 --hashtags=gymmotivation --per-account=20"
 *
 *   # re-analyse a saved run for free
 *   mvnw -q compile exec:java "-Dexec.args=--from-file=research-output/raw_....json"
 * </pre>
 * Options: {@code --profiles=a,b} {@code --hashtags=x,y} {@code --per-account=20} (videos per profile
 * and per hashtag) {@code --max-charge=0.50} (USD cap for the run) {@code --min-videos=5} (videos an
 * account needs before it gets outlier scores) {@code --top=15} {@code --out=research-output}.
 * Every live run saves the raw Apify response next to the CSV report, so it can be re-analysed.
 */
public final class CompetitorVideoResearch {

    static final String ACTOR = "clockworks/tiktok-scraper";

    private static final PrintStream OUT = new PrintStream(System.out, true, StandardCharsets.UTF_8);

    private CompetitorVideoResearch() {
    }

    public static void main(String[] args) throws Exception {
        Map<String, String> opt = parseArgs(args);
        List<String> profiles = list(opt.get("profiles"));
        List<String> hashtags = list(opt.get("hashtags"));
        int perAccount = Integer.parseInt(opt.getOrDefault("per-account", "20"));
        double maxCharge = Double.parseDouble(opt.getOrDefault("max-charge", "0.50"));
        if (maxCharge < 0.50) {
            // Apify rejects lower caps; the real cost is still bounded by the video limit (maxItems).
            System.err.println("--max-charge must be at least 0.50 (Apify's minimum); using 0.50.");
            maxCharge = 0.50;
        }
        int minVideos = Integer.parseInt(opt.getOrDefault("min-videos", "5"));
        int top = Integer.parseInt(opt.getOrDefault("top", "15"));
        Path outDir = Path.of(opt.getOrDefault("out", "research-output"));
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
        ObjectMapper mapper = new ObjectMapper();
        Files.createDirectories(outDir);

        JsonNode items;
        if (opt.containsKey("from-file")) {
            Path file = Path.of(opt.get("from-file"));
            items = mapper.readTree(file.toFile());
            OUT.println("Loaded " + items.size() + " items from " + file + " (no Apify call, no cost)");
        } else {
            if (profiles.isEmpty() && hashtags.isEmpty()) {
                System.err.println("Give --profiles=a,b and/or --hashtags=x,y, or --from-file=raw.json. "
                        + "See the CompetitorVideoResearch class comment.");
                System.exit(2);
            }
            ObjectNode input = tiktokInput(mapper, profiles, hashtags, perAccount);
            int maxItems = (profiles.size() + hashtags.size()) * perAccount;
            OUT.printf(Locale.ROOT, "Running %s: %d profiles, %d hashtags, up to %d videos, cost cap $%.2f ...%n",
                    ACTOR, profiles.size(), hashtags.size(), maxItems, maxCharge);
            items = ApifyClient.fromEnvironment(mapper).runSync(ACTOR, input, maxItems, maxCharge);
            Path raw = outDir.resolve("raw_" + stamp + ".json");
            mapper.writerWithDefaultPrettyPrinter().writeValue(raw.toFile(), items);
            OUT.println("Got " + items.size() + " items; raw data saved to " + raw);
        }

        List<TikTokVideo> videos = new ArrayList<>();
        for (JsonNode item : items) {
            Optional<TikTokVideo> v = TikTokVideo.fromJson(item);
            if (v.isPresent()) {
                videos.add(v.get());
            } else {
                OUT.println("  skipped " + TikTokVideo.skipReason(item));
            }
        }
        List<ScoredVideo> scored = OutlierAnalysis.score(videos, minVideos);
        printReport(OutlierAnalysis.accounts(videos, minVideos), scored, minVideos, top);
        Path csv = outDir.resolve("video_report_" + stamp + ".csv");
        writeCsv(csv, scored);
        OUT.println("\nCSV report: " + csv.toAbsolutePath());
    }

    static ObjectNode tiktokInput(ObjectMapper mapper, List<String> profiles, List<String> hashtags, int perAccount) {
        ObjectNode input = mapper.createObjectNode();
        profiles.forEach(input.putArray("profiles")::add);
        hashtags.forEach(input.putArray("hashtags")::add);
        input.put("resultsPerPage", perAccount);
        input.put("profileSorting", "latest");
        input.putArray("profileScrapeSections").add("videos");
        input.put("excludePinnedPosts", true);
        input.put("scrapeRelatedVideos", false);
        // Downloads are charged extra; fetch videos only for the shortlisted outliers later.
        for (String flag : List.of("shouldDownloadVideos", "shouldDownloadCovers", "shouldDownloadSubtitles",
                "shouldDownloadAvatars", "shouldDownloadMusicCovers", "shouldDownloadSlideshowImages")) {
            input.put(flag, false);
        }
        return input;
    }

    private static void printReport(List<AccountSummary> accounts, List<ScoredVideo> scored, int minVideos, int top) {
        OUT.println("\n=== ACCOUNTS ===");
        for (AccountSummary a : accounts) {
            OUT.printf(Locale.ROOT, "%-28s %3d videos  %,11d followers  median views %,12.0f%s%n",
                    a.account(), a.videos(), a.followers(), a.medianViews(),
                    a.videos() >= minVideos ? "" : "  (too few videos for outlier score)");
        }

        List<ScoredVideo> outliers = scored.stream().filter(s -> !Double.isNaN(s.outlierScore()))
                .sorted(Comparator.comparingDouble(ScoredVideo::outlierScore).reversed()).limit(top).toList();
        OUT.println("\n=== TOP VIDEOS vs THEIR ACCOUNT'S MEDIAN (>= " + OutlierAnalysis.OUTLIER_THRESHOLD + "x = study it) ===");
        if (outliers.isEmpty()) {
            OUT.println("(none: no account has " + minVideos + "+ non-pinned videos; scrape profiles, not only hashtags)");
        }
        outliers.forEach(s -> printVideo(String.format(Locale.ROOT, "%5.1fx", s.outlierScore()), s));

        List<ScoredVideo> perFollower = scored.stream().filter(s -> !Double.isNaN(s.viewsPerFollower()))
                .sorted(Comparator.comparingDouble(ScoredVideo::viewsPerFollower).reversed()).limit(top).toList();
        OUT.println("\n=== TOP VIDEOS BY VIEWS PER FOLLOWER (works for hashtag results) ===");
        perFollower.forEach(s -> printVideo(String.format(Locale.ROOT, "%5.0fx", s.viewsPerFollower()), s));

        List<ScoredVideo> hits = scored.stream().filter(ScoredVideo::isOutlier).toList();
        if (!hits.isEmpty()) {
            List<ScoredVideo> rest = scored.stream()
                    .filter(s -> !Double.isNaN(s.outlierScore()) && !s.isOutlier()).toList();
            OUT.println("\n=== PATTERNS: " + hits.size() + " outliers vs " + rest.size() + " normal videos ===");
            OUT.printf(Locale.ROOT, "median length     %5.0fs vs %5.0fs%n", medianOf(hits, s -> s.video().durationSec()),
                    medianOf(rest, s -> s.video().durationSec()));
            OUT.printf(Locale.ROOT, "median share rate %5.2f%% vs %5.2f%%%n", 100 * medianOf(hits, ScoredVideo::shareRate),
                    100 * medianOf(rest, ScoredVideo::shareRate));
            OUT.printf(Locale.ROOT, "median save rate  %5.2f%% vs %5.2f%%%n", 100 * medianOf(hits, ScoredVideo::saveRate),
                    100 * medianOf(rest, ScoredVideo::saveRate));
            OUT.println("hashtags in outliers: " + OutlierAnalysis.outlierHashtags(scored, 10));
        }
    }

    private static void printVideo(String score, ScoredVideo s) {
        TikTokVideo v = s.video();
        String caption = v.caption().replaceAll("\\s+", " ").strip();
        if (caption.length() > 60) {
            caption = caption.substring(0, 60) + "...";
        }
        String flags = (v.ad() ? "[ad] " : "") + (v.sponsored() ? "[sponsored] " : "");
        OUT.printf(Locale.ROOT, "%s  %-22s %,11d views  share %4.2f%%  save %4.2f%%  %3ds  %s%s%n         %s%n",
                score, v.account(), v.views(), 100 * s.shareRate(), 100 * s.saveRate(), v.durationSec(), flags, caption,
                v.url());
    }

    private static double medianOf(List<ScoredVideo> list, java.util.function.ToDoubleFunction<ScoredVideo> f) {
        double[] values = list.stream().mapToDouble(f).sorted().toArray();
        if (values.length == 0) {
            return Double.NaN;
        }
        int mid = values.length / 2;
        return values.length % 2 == 1 ? values[mid] : (values[mid - 1] + values[mid]) / 2;
    }

    static void writeCsv(Path file, List<ScoredVideo> scored) throws IOException {
        List<ScoredVideo> sorted = scored.stream()
                .sorted(Comparator.comparing((ScoredVideo s) -> s.video().account())
                        .thenComparing(Comparator.comparingLong((ScoredVideo s) -> s.video().views()).reversed()))
                .toList();
        // UTF-8 with BOM so Excel shows emojis and non-English captions correctly.
        try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            w.write('﻿');
            w.write("account,followers,views,likes,comments,shares,saves,duration_s,posted,outlier_score,"
                    + "views_per_follower,share_rate,save_rate,pinned,sponsored,ad,slideshow,hashtags,url,caption\n");
            for (ScoredVideo s : sorted) {
                TikTokVideo v = s.video();
                w.write(String.join(",",
                        csv(v.account()), num(v.followers()), num(v.views()), num(v.likes()), num(v.comments()),
                        num(v.shares()), num(v.saves()), num(v.durationSec()), csv(v.postedIso()),
                        dec(s.outlierScore(), 2), dec(s.viewsPerFollower(), 2), dec(s.shareRate(), 4),
                        dec(s.saveRate(), 4), String.valueOf(v.pinned()), String.valueOf(v.sponsored()),
                        String.valueOf(v.ad()), String.valueOf(v.slideshow()), csv(String.join(" ", v.hashtags())), csv(v.url()),
                        csv(v.caption())));
                w.write('\n');
            }
        }
    }

    private static String num(long n) {
        return Long.toString(n);
    }

    private static String dec(double d, int places) {
        return Double.isNaN(d) ? "" : String.format(Locale.ROOT, "%." + places + "f", d);
    }

    static String csv(String s) {
        String clean = s.replace("\r", " ").replace("\n", " ");
        if (clean.startsWith("=") || clean.startsWith("+") || clean.startsWith("-") || clean.startsWith("@")) {
            clean = "'" + clean;    // stop spreadsheets treating scraped text as a formula
        }
        return "\"" + clean.replace("\"", "\"\"") + "\"";
    }

    private static List<String> list(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split(",")).map(String::strip)
                .map(s -> s.startsWith("@") || s.startsWith("#") ? s.substring(1) : s)
                .filter(s -> !s.isEmpty()).toList();
    }

    private static Map<String, String> parseArgs(String[] args) {
        Map<String, String> opt = new HashMap<>();
        for (String a : args) {
            for (String part : a.split("\\s+")) {   // exec:java may pass everything as one string
                if (part.startsWith("--") && part.contains("=")) {
                    int eq = part.indexOf('=');
                    opt.put(part.substring(2, eq), part.substring(eq + 1));
                } else if (!part.isBlank()) {
                    throw new IllegalArgumentException("Unknown argument: " + part + " (use --name=value)");
                }
            }
        }
        return opt;
    }
}
