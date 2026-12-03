package com.udaan.research.studio;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Apify pay-per-event list prices (free plan) checked on 3 Dec 2026, used only for the up-front
 * estimate. The report shows the amount Apify actually billed.
 */
public final class Prices {

    public static final String TRENDS = "apify/google-trends-scraper";
    public static final String TIKTOK = "clockworks/tiktok-scraper";
    public static final String INSTAGRAM = "apify/instagram-hashtag-scraper";
    public static final String BREAKDOWN = "tubetext/video-breakdown-ai";
    public static final String COMMENTS = "clockworks/tiktok-comments-scraper";

    public static final double TRENDS_PER_TERM = 0.006;
    public static final double TIKTOK_PER_VIDEO = 0.0037;
    public static final double INSTAGRAM_PER_REEL = 0.0026;
    public static final double BREAKDOWN_PER_VIDEO = 0.03;
    public static final double COMMENT = 0.00125;

    private Prices() {
    }

    public static ObjectNode estimate(StudioRequest r, ObjectMapper mapper) {
        double trends = r.trendTerms().size() * TRENDS_PER_TERM;
        double tiktok = r.tiktokKeywords().size() * r.videosPerKeyword() * TIKTOK_PER_VIDEO;
        double insta = r.instagramHashtags().size() * r.reelsPerHashtag() * INSTAGRAM_PER_REEL;
        double breakdown = (r.winnersToAnalyse() + r.losersToAnalyse()) * BREAKDOWN_PER_VIDEO;
        double comments = r.commentVideos() * r.commentsPerVideo() * COMMENT;
        ObjectNode o = mapper.createObjectNode();
        o.put("trends", round(trends));
        o.put("tiktok", round(tiktok));
        o.put("instagram", round(insta));
        o.put("breakdown", round(breakdown));
        o.put("comments", round(comments));
        o.put("total", round(trends + tiktok + insta + breakdown + comments));
        return o;
    }

    static double round(double v) {
        return Math.round(v * 1000) / 1000.0;
    }
}
