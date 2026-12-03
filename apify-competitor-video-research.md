# Apify for Competitor Video Research: What's Working, in Which Niche

*Prices and features below come from vendor pages at the time of research and can change; re-check before committing money.*

---

## 1. The core idea

Engagement numbers tell you *what* worked, not *why*. Apify can automate the whole loop:

1. **Collect**: Apify scrapers pull public videos and their stats (views, likes, comments, shares, saves, captions, hashtags, music, duration, transcripts, the video file) for chosen competitors, hashtags and keywords.
2. **Rank**: compute which videos beat *that account's own normal* performance (an "outlier score"), so small accounts aren't drowned out by big ones.
3. **Analyze**: feed the top outliers to a video-understanding AI model to extract the hook, structure, format, text overlays and call-to-action.
4. **Brief**: turn repeated patterns into a content plan.
5. **Repeat on a schedule** so the picture stays current.

Apify's own "creative intelligence" use case describes exactly this: bulk-download competitor videos from TikTok, Instagram and YouTube by hashtag, keyword or profile, then run AI video analysis to find what makes content perform.

---

## 2. What Apify is (the parts that matter here)

- **Platform + marketplace.** Apify Store lists 100,000+ "Actors" (cloud scrapers/automations). You run one with an input form, get results as a dataset (JSON, CSV, Excel, XML), and can trigger it via API, schedule it, or call it from automation tools.
- **No coding needed to start.** Every account includes **$5 of free monthly usage**; no credit card for the free plan.
- **Integrations** listed on the Actor pages: Zapier, n8n, Make, Slack, Google Sheets, Google Drive, Airbyte, webhooks.
- **API access.** Official client libraries exist for Python and JavaScript. **There is no official Java client**, so for Java we call the documented REST API directly (see Section 6).
- **MCP server** (mcp.apify.com): lets AI assistants such as Claude run Actors directly from chat.
- **Compliance claims:** SOC 2 and GDPR badges on the site.

Source: <https://apify.com/use-cases/creative-intelligence>, <https://apify.com/pricing>

---

## 3. The Actors for video competitor research

| Actor | Does | Pricing seen | Notes |
|---|---|---|---|
| **`clockworks/tiktok-scraper`** | Scrapes by hashtag, profile, keyword search or video URL. Optional download of videos, subtitles, thumbnails. | from **$1.70 / 1,000 results** | ~365K users, 4.7★ (370 reviews). Maintained by Apify. |
| **`apify/instagram-reel-scraper`** | Reels by profile / reel URL: caption, hashtags, views/plays, likes, comments (latest 10), duration, music, sponsored flag, **transcript**, downloaded video. | **$2.60 / 1,000 on the Free plan**, $2.30 on Starter | Has date filter and skip-pinned option; can include or skip "trial reels". |
| **`apify/instagram-hashtag-scraper`** | Posts and reels by hashtag. Best for *niche discovery* rather than known competitors. | per result | Apify recommends it for popular-reels discovery. |
| **`streamers/youtube-shorts-scraper`**, **`streamers/youtube-scraper`** | Shorts and channel videos with views, likes, comments. | per result | Alternative to the YouTube API without quota limits. |
| **`streamers/youtube-video-downloader`** | Bulk MP4/MP3, subtitles, AI transcripts. | per result | Needed only to feed videos to an AI model. |
| **TikTok extras** (Clockworks family) | Trends, Hashtag Analytics, Sound, Comments, Transcript Extractor, Discover/Explore scrapers | varies | Useful for rising sounds and hashtags. |

### Fields you get (TikTok example)
`text` (caption), `playCount`, `diggCount` (likes), `shareCount`, `commentCount`, `collectCount` (saves), `videoMeta.duration`, `musicMeta`, `hashtags`, `createTimeISO`, `authorMeta.fans` (followers), `webVideoUrl`, `isSponsored`, `isSlideshow`, subtitle links.

These fields are enough to compute **views-per-follower**, **share rate**, **save rate**, **duration vs. performance** and **hashtag/sound frequency** without any AI.

---

## 4. How other companies and people use it

**Apify's framing of the use case:**
- Paid media creative strategy: which hooks and formats win in a category
- Competitor creative monitoring: catch breakout formats early
- Cross-platform content research across regions
- Agency creative intelligence: client briefs backed by niche performance data instead of mood boards
- Organic content optimization: spot rising formats early
- Scheduled, recurring creative pipelines

**Named users quoted on that page** (founders and small teams):
- *Eightception*: uses Actors for startup case studies and competitor research, analysing competitors' social strategies and positioning.
- *RootWise*: uses Apify for "surgical social media data acquisition".
- *MARLEY NYC* (influencer agency): tracks **1,200+ influencers** across Instagram and TikTok, scraping on a regular schedule for followers, recent posts, likes and comments, then feeding its own statistical model that scores engagement quality (removes outliers, looks at comment length and depth). The founder says it works as expected about 95% of the time, with an occasional re-run. Takeaway: the scraper is the *input*; the value is the analysis layer you build on top.
- The big-company logos on that page (Decathlon, Microsoft, T-Mobile, Accenture, etc.) are general Apify customers, **not confirmed users of this video-research use case**. Don't claim otherwise.

**The same idea packaged as finished products** (the market validates the workflow):
- **Virlo**: Content Research Agent scans TikTok/Reels/Shorts by niche keyword, an *Outlier Score* flags videos beating the creator's normal, "Orbit" watchlists track competitors, recurring agents re-run automatically.
- **Hootsuite Perch**, **Rival IQ** (from ~$239/mo), **Sprout Social**, **Social Insider**, **Metricool**: competitor benchmarking dashboards.
- Buffer's review notes you don't always need a tool; manual tracking works for small watchlists.

---

## 5. The gym use case

### 5.1 What to collect
1. **Direct competitors**: gyms in your area/market (Instagram + TikTok handles).
2. **Aspirational accounts**: high-performing gyms and trainers anywhere, ideally in a similar language/culture.
3. **Niche hashtags/keywords**: e.g. `gymmotivation`, `fitnesstips`, `homeworkout`, `gymtransformation`, plus local-language tags.

### 5.2 What the analysis should answer
- Which **formats** win: transformations, trainer tips, gym-etiquette skits, member shoutouts, day-in-the-life, equipment tours, challenges, myth-busting, form corrections?
- Which **hooks** (first 2 seconds): a question, a bold claim, a visual shock, on-screen text?
- Best **video length** and posting day/time.
- **CTA type**: "comment X", "DM for a free trial", "tag a gym buddy".
- **Sounds** and **hashtags** that recur in outliers.
- **White space**: topics with many comment questions but few videos.

### 5.3 The outlier score (the key metric)
For each competitor account, take its recent videos (about 20–30):

```
outlier_score = video_views / median_views_of_that_account
```
- 3x or more = "this idea worked, study it".
- Works for tiny accounts: a local gym with 2,000 followers and a 40K-view video is a stronger signal than a global brand with 10M views.
- Also track **share rate** (`shareCount / playCount`) and **save rate** (`collectCount / playCount`). Shares and saves usually indicate more useful or relatable content than likes.

### 5.4 Caution for small or local markets
Small accounts give noisy data (few videos, spikes from paid boosts or giveaways). Mitigations: require at least 10 videos per account, exclude sponsored/ad posts and pinned posts, compare medians rather than averages, and mix in global accounts for format ideas while using local accounts to test cultural fit.

---

## 6. Implementation in Java

Java project files are delivered alongside this document: `pom.xml` and `src/main/java/research/CompetitorVideoResearch.java` (Java 17, Maven, Jackson for JSON, built-in `java.net.http.HttpClient`).

### 6.1 Architecture
```
CompetitorVideoResearch (main)
 ├─ ApifyClient        -> POST /v2/acts/{actor}/run-sync-get-dataset-items
 ├─ parse()            -> JSON items -> Video records (+ outlier, share rate, save rate, views per follower)
 ├─ printTop()         -> ranked console report + pattern stats
 └─ writeCsv()         -> video_report.csv for spreadsheets
```

### 6.2 Setup
1. Create a free Apify account and copy the API token (Console → Settings → API & Integrations).
2. Set it as an environment variable: `export APIFY_TOKEN=your_token`
3. Edit the default profile and hashtag lists in the Java file, or pass them as arguments.
4. Run: `mvn -q compile exec:java`
   With arguments: `mvn -q compile exec:java -Dexec.args="gymA,gymB gymmotivation,homeworkout"`

### 6.3 The key call (REST, because no Java client exists)
```java
HttpClient http = HttpClient.newHttpClient();

URI uri = URI.create("https://api.apify.com/v2/acts/clockworks~tiktok-scraper"
        + "/run-sync-get-dataset-items?format=json&clean=true&token=" + token);

ObjectNode input = mapper.createObjectNode();
input.set("profiles", toArray(List.of("gym_handle_1", "gym_handle_2")));
input.set("hashtags", toArray(List.of("gymmotivation")));
input.put("resultsPerPage", 30);
input.put("profileSorting", "latest");
input.put("shouldDownloadVideos", false);   // download only top outliers later

HttpRequest req = HttpRequest.newBuilder(uri)
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(input)))
        .build();

JsonNode items = mapper.readTree(http.send(req, HttpResponse.BodyHandlers.ofString()).body());
```
Notes:
- In the API URL the Actor ID uses `~` instead of `/` (`clockworks~tiktok-scraper`).
- The synchronous endpoint waits for the run to finish and returns items directly. It suits small jobs; for large jobs use the asynchronous run, then poll, then read the dataset endpoints.
- Items that failed (private profile, deleted post) come back with an `errorCode` field; the code skips and logs them.

### 6.4 The outlier calculation
```java
double med = median(playsOfThatAuthor);              // needs >= MIN_VIDEOS_PER_ACCOUNT
double outlier = med > 0 ? plays / med : Double.NaN;
double shareRate = plays > 0 ? (double) shares / plays : 0;
double saveRate  = plays > 0 ? (double) saves  / plays : 0;
```
Hashtag results usually contain one or two videos per author, so the code also ranks by **views-per-follower** for those.

### 6.5 Implementation phases

**Phase 0: manual test (free credit).**
Run the TikTok Scraper and Instagram Reel Scraper from the Apify web console with 5 competitor profiles and 2 hashtags. Export the CSV, sort by views, and watch the top videos manually. Goal: confirm the data is good enough before building more.

**Phase 1: Java scraper + CSV.**
Run `CompetitorVideoResearch` against the same inputs. Compare its outlier list with what you saw manually. Add the Instagram Reel Scraper as a second call with the same client method (Actor ID `apify~instagram-reel-scraper`; its input takes profile usernames/URLs, so check the Actor's Input tab).

**Phase 2: AI video analysis.**
- Enable video download only for the **top outliers**, not every video.
- Send each clip (or its transcript) to a video-capable model and request structured JSON:
  ```
  hook_type, hook_text (first 3 seconds), format, scene_count, avg_cut_length,
  text_overlay_style, music_type, cta, on_screen_person (trainer/member/none),
  setting, why_it_might_work (one sentence)
  ```
- Count which `hook_type` and `format` values dominate among outliers.
- Cheaper first step: the Instagram and TikTok scrapers can return **transcripts/subtitles**, so hooks can be analysed from text alone and only the shortlist needs real video analysis.
- Cost note: Gemini-class models count roughly 260–300 tokens per second of video, so a 30-second reel is about 8K input tokens. A third-party page quotes about $0.075 per 1M video input tokens for a Flash-class model (**verify against Google's current pricing**); at that rate one clip costs well under a cent. Batch processing is listed at a 50% discount.

**Phase 3: brief generator.**
Feed the structured outlier data to an LLM: "Using these outlier gym videos, propose 5 reel concepts for our gym, each with hook line, shot list, caption and CTA. Adapt the pattern; do not copy any specific video."

**Phase 4: automation (optional).**
Use Apify's built-in schedules (or a scheduler such as cron or a Java `ScheduledExecutorService`) to run the job on a recurring basis, store results over time, and track whether formats keep winning. The Apify MCP server lets Claude trigger scrapes from chat.

---

## 7. Cost model (worked example)

Assumptions: 20 gyms × 30 recent videos × 2 platforms = **1,200 videos per run**.

| Item | Estimate |
|---|---|
| Instagram reels (600) at $2.60 / 1,000 (Free-plan rate) | ≈ $1.56 |
| TikTok videos (600) at "from $1.70" / 1,000 | ≈ $1.02 or more (check the actual tier) |
| **Total per run** | **≈ $2.60–$4** |
| AI analysis of the top ~30 clips per run | well under $1 at Flash-class rates |

- The free $5 credit covers roughly **1,900 Instagram reels** by Apify's own math, enough to prototype.
- The Starter plan ($19, including $19 of usage) covers many runs of the example above.
- Unused credit **expires** at the end of the billing cycle.
- On the Free plan, usage **stops** when credit runs out; paid plans can go over and are billed for the excess.
- Video downloads and add-ons may be separate paid events; check each Actor's Pricing tab.
- Students get 50% off paid plans; startups get 30% off the Scale plan (per the pricing FAQ).

---

## 8. Risks and limitations

**Legal / policy**
- Apify says its scrapers collect only **public** data, not private data, and that results may still contain personal data under GDPR-style laws. You must decide whether your use is legitimate.
- A US federal court ruling (Meta v. Bright Data) held that Meta's terms did not prohibit **logged-off scraping of public** Facebook/Instagram data. It is a single district-court decision on a contract claim, not a blanket permission, and it does not cover TikTok or other jurisdictions. TikTok's terms generally restrict automated collection (general knowledge; **verify**). This is not legal advice.
- Scrape public pages only; never use your own logged-in account for scraping.
- **Study patterns; don't repost or re-upload competitors' videos.** Copying content raises copyright issues beyond scraping law.

**Data quality**
- Counts are a **snapshot** at run time and can differ from what you see logged in (engagement from private accounts is hidden to logged-out viewers).
- Instagram "downloaded video" links expire after a short period, so save what you need.
- Scrapers can break when platforms change; occasional re-runs should be expected.
- Instagram results can include "trial reels" unless you skip them.

**Analytical**
- Views are not business results. A viral gym video may bring no members. Track **DMs, profile visits and trial sign-ups** in your own account and tie them back to format.
- The AI's "why it worked" is a hypothesis; test it by posting.
- Small-market sample sizes (see 5.4).

---

## 9. Alternatives and when to prefer them

| Option | Good for | Trade-off |
|---|---|---|
| **Manual** (TikTok/IG search, saved folders, TikTok Creative Center) | Free; fine for a handful of competitors | Slow; no outlier math |
| **Virlo** | Ready-made niche reports, outlier score, watchlists | Subscription; less control |
| **Rival IQ / Social Insider / Metricool / Hootsuite Perch / Sprout** | Benchmark dashboards, client reports | Mostly account-level metrics, less creative analysis |
| **Bright Data / other scraping APIs** | Heavy-duty scraping | More engineering, higher cost |
| **Apify + Java (this document)** | Flexible, low cost, full data ownership, any AI model | You build the analysis layer |

Recommendation: start with Phase 0 on Apify's free credit, then move to the Java pipeline; buy a packaged tool only if maintaining the pipeline becomes a burden.

---

## 10. Open questions before going deeper

1. **Which platforms** matter for the target gyms (Instagram, TikTok, YouTube Shorts, Facebook)?
2. **Which region/language** are we researching (local market or global)?
3. **Internal tool or client service** for gym owners? A service needs per-client watchlists, reporting and a terms review.
4. **What counts as success**: views, followers or memberships?
5. **Build vs buy**: is a CSV enough, or should the brief be fully automated?
6. **Budget ceiling** for scraping plus AI.

---

## 11. Suggested next steps

1. Pick 10 competitor handles and 5 hashtags.
2. Run Phase 0 and review the top videos manually.
3. Run the Java program on the same inputs and compare.
4. Add the Instagram Reel Scraper call.
5. Draft the AI-analysis JSON schema (Phase 2) and test it on a few clips.

---

## Sources

- Apify, "See what makes video content perform": <https://apify.com/use-cases/creative-intelligence>
- Apify pricing: <https://apify.com/pricing>
- TikTok Scraper (Clockworks): <https://apify.com/clockworks/tiktok-scraper>
- Instagram Reel Scraper: <https://apify.com/apify/instagram-reel-scraper>
- MARLEY NYC case study: <https://blog.apify.com/how-marley-nyc-uses-apify/>
- Virlo guide to competitive analysis: <https://virlo.ai/blog/social-media-competitive-analysis-what-works-and-how-to-do-it>
- Hootsuite competitor-analysis tools roundup: <https://blog.hootsuite.com/social-media-competitor-analysis-tools/>
- Buffer competitor analysis tools: <https://buffer.com/resources/competitor-analysis-tools/>
- Meta v. Bright Data coverage: <https://www.mediapost.com/publications/article/392920/judge-sides-against-meta-in-battle-over-scraping-p.html>, <https://www.fbm.com/technology/publications/major-decision-affects-law-of-scraping-and-online-data-collection-meta-platforms-v-bright-data/>
- Gemini video token figures (third-party): <https://github.com/UditAkhourii/cdaf/wiki>, <https://pypi.org/project/merleau/> (verify against Google's pricing page)
