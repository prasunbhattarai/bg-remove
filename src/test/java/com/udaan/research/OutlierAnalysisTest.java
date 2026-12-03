package com.udaan.research;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.udaan.research.OutlierAnalysis.ScoredVideo;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OutlierAnalysisTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private static TikTokVideo video(String account, long followers, long views, boolean pinned) {
        return video(account, followers, views, pinned, false);
    }

    private static TikTokVideo video(String account, long followers, long views, boolean pinned, boolean ad) {
        return new TikTokVideo(account, followers, views, 0, 0, views / 100, views / 50, 20, "2026-11-01T00:00:00Z",
                "caption", "https://www.tiktok.com/@" + account + "/video/" + views, List.of("gym"), pinned, false, ad,
                false);
    }

    @Test
    void outlierScoreIsViewsOverAccountMedian() {
        List<TikTokVideo> videos = new ArrayList<>();
        for (long v : new long[]{1000, 1000, 1000, 1000, 5000}) {
            videos.add(video("smallgym", 2000, v, false));
        }
        List<ScoredVideo> scored = OutlierAnalysis.score(videos, 5);
        ScoredVideo best = scored.get(4);
        assertEquals(5.0, best.outlierScore(), 1e-9);
        assertTrue(best.isOutlier());
        assertFalse(scored.get(0).isOutlier());
        assertEquals(2.5, best.viewsPerFollower(), 1e-9);
        assertEquals(0.01, best.shareRate(), 1e-9);
        assertEquals(0.02, best.saveRate(), 1e-9);
    }

    @Test
    void accountsWithTooFewVideosGetNoOutlierScore() {
        List<ScoredVideo> scored = OutlierAnalysis.score(List.of(video("hashtaghit", 100, 50_000, false)), 5);
        assertTrue(Double.isNaN(scored.get(0).outlierScore()));
        assertEquals(500.0, scored.get(0).viewsPerFollower(), 1e-9);
    }

    @Test
    void pinnedVideosAreLeftOutOfTheMedian() {
        List<TikTokVideo> videos = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            videos.add(video("gym", 1000, 100, false));
        }
        videos.add(video("gym", 1000, 1_000_000, true));
        videos.add(video("gym", 1000, 1_000_000, true));
        videos.add(video("gym", 1000, 1_000_000, true));
        assertEquals(10_000.0, OutlierAnalysis.score(videos, 5).get(5).outlierScore(), 1e-9);
    }

    @Test
    void adsAreLeftOutOfTheMedianWhenEnoughOrganicVideosRemain() {
        List<TikTokVideo> videos = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            videos.add(video("gym", 1000, 100, false, false));
        }
        for (int i = 0; i < 3; i++) {
            videos.add(video("gym", 1000, 50_000, false, true));
        }
        assertEquals(500.0, OutlierAnalysis.score(videos, 5).get(5).outlierScore(), 1e-9);
    }

    @Test
    void accountThatBoostsMostPostsFallsBackToAllVideos() {
        // Like the real gymshark run: 9 of 10 recent posts were ads.
        List<TikTokVideo> videos = new ArrayList<>();
        videos.add(video("brand", 1000, 100, false, false));
        for (long v : new long[]{100, 100, 100, 100, 100, 100, 100, 100, 900}) {
            videos.add(video("brand", 1000, v, false, true));
        }
        List<ScoredVideo> scored = OutlierAnalysis.score(videos, 5);
        assertEquals(9.0, scored.get(9).outlierScore(), 1e-9);
        assertTrue(scored.get(9).isOutlier());
    }

    @Test
    void parsesVideoItemsAndSkipsErrorAndEmptyProfileItems() throws Exception {
        JsonNode items = mapper.readTree("""
                [
                  {"webVideoUrl":"https://www.tiktok.com/@gym/video/1","playCount":1200,"diggCount":90,
                   "shareCount":12,"commentCount":3,"collectCount":30,"createTimeISO":"2026-11-01T10:00:00.000Z",
                   "text":"Leg day","isPinned":false,"isAd":true,"authorMeta":{"name":"gym","fans":400},
                   "videoMeta":{"duration":17},"hashtags":[{"name":"GymTok"},{"name":""}]},
                  {"url":"https://www.tiktok.com/@private","input":"private","error":"Profile is private",
                   "errorCode":"PROFILE_PRIVATE"},
                  {"input":"empty","note":"Profile has no videos (or is behind a login wall)",
                   "authorMeta":{"name":"empty","fans":19}}
                ]""");
        TikTokVideo v = TikTokVideo.fromJson(items.get(0)).orElseThrow();
        assertEquals("gym", v.account());
        assertEquals(400, v.followers());
        assertEquals(1200, v.views());
        assertEquals(30, v.saves());
        assertEquals(17, v.durationSec());
        assertEquals(List.of("gymtok"), v.hashtags());
        assertTrue(v.ad());
        assertFalse(v.sponsored());
        assertTrue(TikTokVideo.fromJson(items.get(1)).isEmpty());
        assertTrue(TikTokVideo.skipReason(items.get(1)).contains("PROFILE_PRIVATE"));
        assertTrue(TikTokVideo.fromJson(items.get(2)).isEmpty());
        assertTrue(TikTokVideo.skipReason(items.get(2)).contains("no videos"));
    }

    @Test
    void inputTurnsOffPaidDownloads() {
        JsonNode input = CompetitorVideoResearch.tiktokInput(mapper, List.of("gym1"), List.of("gymtok"), 20);
        assertEquals("gym1", input.path("profiles").get(0).asText());
        assertEquals(20, input.path("resultsPerPage").asInt());
        assertFalse(input.path("shouldDownloadVideos").asBoolean(true));
        assertTrue(input.path("excludePinnedPosts").asBoolean());
    }

    @Test
    void csvEscapesQuotesNewlinesAndFormulas() {
        assertEquals("\"say \"\"hi\"\" now\"", CompetitorVideoResearch.csv("say \"hi\"\nnow"));
        assertEquals("\"'=HYPERLINK(1)\"", CompetitorVideoResearch.csv("=HYPERLINK(1)"));
    }
}
