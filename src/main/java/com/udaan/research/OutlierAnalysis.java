package com.udaan.research;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Scores videos against their own account's normal performance.
 * <ul>
 *   <li><b>outlier score</b> = views / median views of that account's videos. Needs at least
 *       {@code minVideosPerAccount} videos from the account, otherwise NaN (one hashtag hit per
 *       account tells you nothing about that account's normal).</li>
 *   <li><b>views per follower</b>: works for any video, used for hashtag results.</li>
 *   <li><b>share rate / save rate</b> = shares or saves / views.</li>
 * </ul>
 * Pinned, sponsored and ad (paid-boost) videos are kept in the output but left out of the median,
 * since pins are usually old hits and boosted posts are pushed with money. Many gyms boost most of
 * their posts, so when that leaves fewer than {@code minVideosPerAccount} videos the median falls
 * back to all non-pinned videos.
 */
public final class OutlierAnalysis {

    public static final double OUTLIER_THRESHOLD = 3.0;

    public record ScoredVideo(TikTokVideo video, double outlierScore, double viewsPerFollower,
                              double shareRate, double saveRate) {
        public boolean isOutlier() {
            return !Double.isNaN(outlierScore) && outlierScore >= OUTLIER_THRESHOLD;
        }
    }

    public record AccountSummary(String account, long followers, int videos, double medianViews) {
    }

    private OutlierAnalysis() {
    }

    public static List<AccountSummary> accounts(List<TikTokVideo> videos, int minVideosPerAccount) {
        Map<String, List<TikTokVideo>> byAccount = groupByAccount(videos);
        List<AccountSummary> out = new ArrayList<>();
        byAccount.forEach((account, list) -> out.add(new AccountSummary(
                account, list.get(0).followers(), list.size(), median(baseline(list, minVideosPerAccount)))));
        out.sort(Comparator.comparingInt(AccountSummary::videos).reversed()
                .thenComparing(AccountSummary::account));
        return out;
    }

    public static List<ScoredVideo> score(List<TikTokVideo> videos, int minVideosPerAccount) {
        Map<String, Double> medians = new HashMap<>();
        groupByAccount(videos).forEach((account, list) -> {
            List<Long> base = baseline(list, minVideosPerAccount);
            if (base.size() >= minVideosPerAccount) {
                medians.put(account, median(base));
            }
        });
        List<ScoredVideo> out = new ArrayList<>(videos.size());
        for (TikTokVideo v : videos) {
            Double med = medians.get(v.account());
            double outlier = med == null || med <= 0 ? Double.NaN : v.views() / med;
            double perFollower = v.followers() > 0 ? (double) v.views() / v.followers() : Double.NaN;
            double shareRate = v.views() > 0 ? (double) v.shares() / v.views() : 0;
            double saveRate = v.views() > 0 ? (double) v.saves() / v.views() : 0;
            out.add(new ScoredVideo(v, outlier, perFollower, shareRate, saveRate));
        }
        return out;
    }

    /** Hashtags ranked by how many outlier videos use them. */
    public static List<Map.Entry<String, Long>> outlierHashtags(List<ScoredVideo> scored, int limit) {
        return scored.stream().filter(ScoredVideo::isOutlier)
                .flatMap(s -> s.video().hashtags().stream())
                .collect(Collectors.groupingBy(t -> t, Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(limit)
                .toList();
    }

    static double median(List<Long> values) {
        if (values.isEmpty()) {
            return Double.NaN;
        }
        List<Long> sorted = values.stream().sorted().toList();
        int mid = sorted.size() / 2;
        return sorted.size() % 2 == 1 ? sorted.get(mid) : (sorted.get(mid - 1) + sorted.get(mid)) / 2.0;
    }

    private static List<Long> baseline(List<TikTokVideo> list, int minVideos) {
        List<Long> organic = list.stream().filter(v -> !v.pinned() && !v.sponsored() && !v.ad())
                .map(TikTokVideo::views).toList();
        if (organic.size() >= minVideos) {
            return organic;
        }
        return list.stream().filter(v -> !v.pinned()).map(TikTokVideo::views).toList();
    }

    private static Map<String, List<TikTokVideo>> groupByAccount(List<TikTokVideo> videos) {
        Map<String, List<TikTokVideo>> byAccount = new LinkedHashMap<>();
        for (TikTokVideo v : videos) {
            byAccount.computeIfAbsent(v.account(), k -> new ArrayList<>()).add(v);
        }
        return byAccount;
    }
}
