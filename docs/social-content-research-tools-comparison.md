# Social Content Research: Tool Comparison, Scenarios and Implementation Model



## 1. Summary

**Goal (revised).** For any client and topic (e.g. "gym in Itahari", "momo restaurant in Dharan", "bridal makeup in Kathmandu"), answer two questions:

1. **What is working?** Which themes, formats, hooks and angles are succeeding in that topic on social media right now.
2. **What should I post?** A concrete, client-specific content plan.

The focus is the **content itself** (what is said and shown), **not** competitors' follower counts or account statistics. Performance numbers are used only internally, as a signal to decide which content counts as "working". They are not the output.

**Tools compared:** 7 options in 3 groups:

| Group | Options |
|---|---|
| Paid data APIs (managed) | **Apify**, **ScrapeCreators**, **EnsembleData**, **Bright Data** |
| Self-hosted open source (our own server) | **yt-dlp, TikTokApi, Instaloader, Crawlee/Playwright, faster-whisper, local LLM** |
| Free official sources | **YouTube Data API**, **Instagram Graph API (hashtag search)**, **TikTok Creative Center** |
| Ready-made SaaS (buy, not build) | **Virlo**, **Sandcastles** |

**Recommendation:**

- **Build a hybrid on our own server** (Scenario H in section 6).
- Use **free official sources** wherever they work (YouTube, Instagram hashtag search), and a **pay-as-you-go API for TikTok**, which is the hardest platform to collect from.
- Keep **Apify as the fallback**, since it is already built and tested.
- Run the analysis (transcripts and AI) ourselves.

Estimated cost is **about $0.30–0.70 per client per month**, against about $2 with Apify alone and $49+ a month for SaaS. A fully self-hosted scraper is **not** recommended as the main source: proxy costs and frequent breakage make it more expensive and less reliable at our scale (section 5.3).

**Before committing**, run the 1-week **bake-off** in section 9 on the same two topics. Several prices below come from third-party sources and must be confirmed.

---

## 2. What the system must deliver

### 2.1 Input: a client profile

| Field | Example |
|---|---|
| Topic / industry | Gym, fitness |
| Location | Itahari, Sunsari, Nepal |
| Language | Nepali, Romanized Nepali, English |
| Platforms | TikTok, Instagram, YouTube Shorts |
| Brand notes | Family-friendly, ladies' batch, budget pricing |
| Seed keywords (optional) | "gym itahari", "nepali gym", "fitness nepal" |

### 2.2 Output: a "What's working / What to post" report

**Part 1: What is working in this topic**
- Top **themes** (e.g. "first day at the gym", "gym humour", "Nepali diet for muscle")
- Top **formats** (skit, tutorial, transformation, POV, talking head, group class)
- Typical **hooks** (the first 3 seconds), quoted examples
- **Angles and emotions** (humour, inspiration, education, local pride)
- **Calls to action** that appear in successful posts
- **Sounds / music** and hashtags that recur
- **Content gaps**: questions people ask in comments that nobody answers

**Part 2: What you should post**
- 8–12 ideas, each with: hook line, short script or shot list, format, length, caption, CTA, best platform
- What to stop doing (formats that consistently fail)

### 2.3 Data needed to produce this

| Need | Why | Typical source |
|---|---|---|
| **Topic discovery**: posts found by keyword / hashtag | Find what exists in the topic, not just known accounts | Search endpoints |
| **Caption + hashtags** | Text meaning | All sources |
| **Transcript** (spoken words) | Hooks and scripts are mostly spoken | Platform captions, or speech-to-text |
| **Video frames / on-screen text** (top posts only) | Format, visual hook | Multimodal AI |
| **A relative performance signal** (views / likes / shares) | Separate "working" from "not working" | All sources (used internally only) |
| **Comments** (optional) | Content gaps, audience questions | Comment endpoints |

**Key requirement:** **search by keyword or hashtag** and **transcripts**. The current Apify setup scrapes **known accounts**; the new goal needs **topic search**.

---

## 3. Processing pipeline (same for every tool option)

```
 Client profile (topic, place, language, platforms)
        |
 1. EXPAND     AI turns the topic into 10-20 keywords + hashtags (English + Nepali + Romanized)
        |
 2. DISCOVER   Search each platform: top ~30 posts per keyword          <-- data tool (the part we compare)
        |
 3. COLLECT    Caption, hashtags, sound, length, transcript, performance signal
        |
 4. FILTER     Remove duplicates, irrelevant and very old posts; rank by relative performance
        |
 5. UNDERSTAND AI reads each post -> theme, format, hook, angle, CTA, emotion   <-- analysis layer
               Top ~20 posts: AI also watches the video (visual hook, on-screen text)
        |
 6. SYNTHESISE Group into patterns; compare "working" vs "not working"
        |
 7. ANSWER     "What's working" + "What to post" report for this client
        |
 8. REPEAT     Monthly; add the client's own results to learn what really converts
```

Only step 2 (and part of step 3) depends on which data tool we choose. Steps 1, 4–8 are our own code and AI prompts, identical in all scenarios.

---

## 4. The tools

### 4.1 Apify (current; managed marketplace)

| | |
|---|---|
| What | Cloud platform with ready-made scrapers ("Actors") for TikTok, Instagram, YouTube, Facebook and more |
| Topic search | Yes: hashtag and keyword search Actors |
| Transcripts | Yes, via separate transcript Actors: about **$1 per 1,000** videos (several Actors; no charge when a video has no captions) |
| Price | TikTok Scraper **from $3.70 / 1,000 results** (free plan); lower on paid plans. **$5 free credit per month** |
| Our experience | Tested: 60 of 60 videos collected; good data; clear errors |
| Strengths | Huge choice, no maintenance, schedules, already integrated in our Java code |
| Weaknesses | Most expensive per result of the paid APIs; quality varies between Actors made by different developers |

### 4.2 ScrapeCreators (pay-as-you-go social API)

| | |
|---|---|
| What | One REST API for TikTok, Instagram, YouTube, Twitter/X, Facebook, Reddit and more |
| Topic search | Yes: e.g. `GET /v1/tiktok/search/keyword` (date and sort filters), Instagram hashtag search |
| Transcripts | Yes: e.g. `GET /v1/tiktok/video/transcript` (1 credit; reported +10 with AI fallback) |
| Price | **Credits, no subscription, credits never expire.** $47 = 25,000 credits ($1.88 / 1,000 requests); $497 = 500,000 ($0.99 / 1,000). Most endpoints 1 credit per request. **100 free credits** to test |
| Strengths | Cheapest for our volume; pay only for what is used; simple; covers all our platforms |
| Weaknesses | Small company (supplier risk); price per *request*, not per result, so results per search page must be checked; pricing comes mostly from third-party reviews (**verify**) |

### 4.3 EnsembleData (subscription social API)

| | |
|---|---|
| What | Real-time social media API (TikTok, Instagram, YouTube and others) |
| Topic search | Yes: TikTok keyword search reported at **20 posts per unit** |
| Transcripts | Not confirmed (**verify**); may need our own speech-to-text |
| Price | **Daily units.** Free trial 50 units/day. Paid from **$100/month for 1,500 units/day** up to $1,400/month for 50,000/day. Units reset daily at 00:00 UTC, **no rollover**. Instagram endpoints cost more units. Failed calls caused by them are not charged |
| Strengths | Very cheap per result once volume is high; built for agencies |
| Weaknesses | Monthly commitment from $100; unused daily units are lost; unit costs per endpoint differ between their pricing page and docs (per third-party reports) |

### 4.4 Bright Data (enterprise scraping platform)

| | |
|---|---|
| What | Large data company: scraper APIs and ready datasets for TikTok, Instagram, YouTube and many sites |
| Topic search | Supports discovery inputs on some scrapers (**verify** keyword support for TikTok/Instagram) |
| Transcripts | Not a core feature (**verify**); plan on our own speech-to-text |
| Price | Pay-as-you-go **$1.50 / 1,000 records**; Scale plan ~$499/month. **5,000 free records per month** (shared with their other products) |
| Strengths | Very reliable, large scale, strong compliance/legal team |
| Weaknesses | Built for large companies; more setup; some inputs billed even if they fail; overkill for small volumes |

### 4.5 Self-hosted open source (our own server)

| Component | Role | Status (Dec 2026) |
|---|---|---|
| **yt-dlp** | Metadata, subtitles and downloads for YouTube, TikTok, Instagram and 1,000+ sites | Very active (release 2026.11.23). **Our test:** YouTube keyword search worked with no API key (8 results in 2.6 s); a single TikTok video's data worked; **TikTok hashtag discovery marked broken**; Instagram redirected to login |
| **TikTokApi** (Python) | Unofficial TikTok wrapper: trending, hashtag, user, video data | Active (updated Nov 2026, 6.7K+ GitHub stars). Uses a headless browser; breaks when TikTok changes; needs proxies at volume |
| **Instaloader** (Python) | Instagram posts, profiles, hashtags | Active (v4.15.x). **Hashtag access now generally needs a logged-in account**, which risks that account being blocked |
| **Crawlee + Playwright** | Framework (by Apify, Apache-2.0) to build our own scrapers; same engine Apify uses | Stable, free; we write and maintain the scraping logic |
| **faster-whisper** | Speech-to-text on our server (transcripts) | Free; 4–10× faster than original Whisper; CPU-only is slow, so benchmark it |
| **Local LLM** (e.g. via Ollama) | Content analysis without an AI API | Free per use; needs a bigger server (16 GB+ RAM); expected to be weaker than hosted models, especially on Nepali text (to be tested) |

**Hidden costs of self-hosting:**
- **Server:** an entry Hetzner VPS is about €5–6/month (CX23); a server able to run a local LLM is about €15–30/month.
- **Residential proxies:** TikTok and Instagram block datacenter (server) IPs. Residential proxies cost about **$1–8 per GB** (market median about $3–4/GB). Some cheap providers have been linked to abusive proxy networks, so vet suppliers.
- **Maintenance:** platforms change often. Expect regular fixes, which take developer time.
- **Account risk:** Instagram hashtag scraping needs a login, so we would risk our own accounts.

### 4.6 Free official sources

| Source | What it gives | Limits |
|---|---|---|
| **YouTube Data API v3** | Keyword search of videos/Shorts, titles, descriptions, stats; captions via yt-dlp | Free **10,000 units/day**; one search = 100 units, so **~100 searches/day** |
| **Instagram Graph API: Hashtag Search** (`top_media`, `recent_media`) | Top and recent posts for a hashtag: caption, media type, like/comment counts; **includes Reels** | Free, but needs an Instagram **Business/Creator account**, Meta **App Review** ("Instagram Public Content Access"). **30 unique hashtags per 7 days per account.** No usernames returned. From **16 Feb 2027** `top_media` changes (max 200 results per query) |
| **TikTok Creative Center: Trend Discovery** | Trending hashtags, songs, creators and videos by region and industry | Free, no login. Website only (no official API). **Nepal region not confirmed** (check) |
| **TikTok Research API** | Full TikTok data | **Not available to us**: academic, non-commercial only |

### 4.7 Ready-made SaaS (buy instead of build)

| Tool | What | Price |
|---|---|---|
| **Virlo** | Finds outlier videos on TikTok/Reels/Shorts by niche; research agents; API | Starter ~$49/month, Pro ~$199/month (third-party figures); API ~$0.50 per research call |
| **Sandcastles** | Viral video research + AI script writing | Pro $49/month (100 credits), Visionary $99, Titan $499 (with API) |

Good for a single creator; for an agency with many clients they cost more, offer less control over local (Nepali) context, and the data is not ours.

---

## 5. Comparison

### 5.1 Features

| | Apify | ScrapeCreators | EnsembleData | Bright Data | Self-hosted OSS | Free official | SaaS |
|---|---|---|---|---|---|---|---|
| TikTok keyword / hashtag search | ✅ | ✅ | ✅ | ⚠️ verify | ⚠️ fragile | ⚠️ trends only | ✅ |
| Instagram hashtag / Reels search | ✅ | ✅ | ✅ | ⚠️ verify | ❌ needs login | ✅ (30 tags/week) | ✅ |
| YouTube / Shorts search | ✅ | ✅ | ✅ | ✅ | ✅ (tested) | ✅ (100/day) | ✅ |
| Facebook | ✅ | ✅ | ⚠️ | ✅ | ❌ | ❌ | ❌ |
| Transcripts | ✅ (extra Actor) | ✅ | ⚠️ verify | ❌ own STT | ✅ own STT | YouTube only | ✅ |
| Comments | ✅ | ✅ | ✅ | ✅ | ⚠️ | ⚠️ limited | ⚠️ |
| Content analysis included | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ | ✅ |
| Data owned by us | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ❌ |
| Works with our Java code | ✅ done | REST | REST | REST | via Python service | REST | API (some) |

### 5.2 Performance and risk

Ratings: ★★★ good, ★★ medium, ★ weak.

| | Apify | ScrapeCreators | EnsembleData | Bright Data | Self-hosted OSS | Free official |
|---|---|---|---|---|---|---|
| Reliability | ★★★ (tested) | ★★ (to test) | ★★ (to test) | ★★★ | ★ | ★★★ |
| Speed | ★★ (minutes per run) | ★★★ (real-time) | ★★★ (real-time) | ★★ | ★★ | ★★★ |
| Setup effort | ★★★ done | ★★★ | ★★★ | ★★ | ★ | ★★ (Meta review) |
| Maintenance | ★★★ none | ★★★ none | ★★★ none | ★★★ none | ★ high | ★★★ |
| Scale to 50+ clients | ★★★ | ★★★ | ★★★ | ★★★ | ★★ | ★ (quotas) |
| Supplier / legal risk | ★★ | ★★ | ★★ | ★★★ | ★ (ToS, account bans) | ★★★ (official) |

### 5.3 Cost

**Workload assumed for one client per month:**
- **Discovery:** 3 platforms × 5 keywords × 30 posts = **450 posts**.
- **Transcripts:** for the best **150** posts, about 30 seconds each, which is **75 minutes** of audio.
- **AI analysis:** text of all 150 posts, plus the video itself for the top **20**.

**Analysis layer** (same for all API scenarios):

| Item | Option | Cost per client / month |
|---|---|---|
| AI analysis | Gemini 2.5 Flash ($0.30 per 1M input tokens incl. video; $2.50 per 1M output): ~270K input + ~60K output tokens | **≈ $0.25** |
| Transcripts (if the data tool doesn't give them) | Hosted speech-to-text (~$0.003–0.006/min × 75 min) | ≈ $0.25–0.45 |
| Transcripts (self-hosted) | faster-whisper on our server | $0 extra (CPU time) |

**Total cost per month** (data + analysis; estimates, see assumptions):

| Scenario | 1 client | 10 clients | 50 clients | Notes |
|---|---|---|---|---|
| **A. Apify only** | ~$2.10 | ~$21 | ~$105 | $3.70/1K results + $1/1K transcripts; first ~2 clients covered by $5 free credit; cheaper on paid plans |
| **B. ScrapeCreators** | ~$0.65 | ~$7 | ~$33 | ~200 credits per client; a $47 pack covers ~125 client-reports; credits never expire |
| **C. EnsembleData** | ~$0.60 (free tier) | ~$6 (free tier, if units suffice) | ~$130 ($100 plan + analysis) | Daily unit cap; transcripts need own STT (~$0.35/client) |
| **D. Bright Data** | ~$0.60 (free tier) | ~$8 (5K free, then paid) | ~$68 | 600 records per client at $1.50/1K after the 5K free; own STT |
| **E. Fully self-hosted** | ~$18 | ~$40 | ~$150 | €6–20 server + ~$2–3 proxies per client + **developer time** for fixes |
| **F. Free official only** | $0.25 | $2.50 | not possible | Quotas: 30 IG hashtags/week, 100 YouTube searches/day; **no TikTok search** |
| **G. SaaS (Virlo / Sandcastles)** | $49 | $49–199 | $199–499 | Per seat; includes analysis; data not ours |
| **H. Hybrid (recommended)** | **~$0.45** | **~$4** | **~$25** | Free official for YouTube + Instagram, ScrapeCreators for TikTok, Apify fallback, our own analysis |

**Why self-hosting is not the cheapest:** TikTok and Instagram block server IPs, so residential proxies (~$2–3 per client per month) are needed. That already costs more than ScrapeCreators charges for the same data. On top come the fixed server cost and, above all, repair work every time a platform changes. Self-hosting pays off only for **YouTube** (free, tested) and for **analysis** (transcription, AI).

---

## 6. Scenarios

Each scenario is a complete way of running the service.

### Scenario A: Apify only (current)
- **How:** extend our Java tool with Apify's keyword/hashtag search and transcript Actors.
- **Best when:** we want results this week with no new suppliers.
- **Pros:** already built and tested; all platforms; no maintenance.
- **Cons:** highest per-result cost among the APIs; Actor quality varies.
- **Verdict:** good **fallback**; not the cheapest main source.

### Scenario B: ScrapeCreators + our analysis
- **How:** one REST API for search + transcripts on TikTok, Instagram, YouTube.
- **Best when:** low, uneven volume (a few to ~50 clients) and we want pay-per-use.
- **Pros:** cheapest at small scale; credits never expire; transcripts included.
- **Cons:** small supplier; per-request pricing must be checked in practice.
- **Verdict:** strongest **paid main source** candidate. Confirm in the bake-off.

### Scenario C: EnsembleData + our analysis
- **How:** subscription API with daily units.
- **Best when:** steady high volume (50+ clients) with daily jobs.
- **Pros:** very low cost per result at scale; free trial tier.
- **Cons:** $100/month minimum once past the trial; daily units expire; transcripts unclear.
- **Verdict:** **candidate for later**, when volume justifies a subscription.

### Scenario D: Bright Data + our analysis
- **How:** enterprise scraper APIs / datasets.
- **Best when:** large clients that need guaranteed delivery, compliance paperwork, or very large volumes.
- **Pros:** most robust; 5,000 free records a month.
- **Cons:** more complex; keyword discovery and transcripts need checking; enterprise pricing beyond the free tier.
- **Verdict:** **not needed now**; keep for enterprise-scale work.

### Scenario E: Fully self-hosted open source
- **How:** yt-dlp + TikTokApi + Instaloader / Crawlee on our VPS, residential proxies, faster-whisper, local LLM.
- **Best when:** data must never leave our server, or volume is very high and we have a developer to maintain scrapers.
- **Pros:** full control; no per-call supplier fees; data fully ours.
- **Cons:** TikTok discovery is fragile (hashtag extraction broken in our test); Instagram needs logged-in accounts (ban risk); proxies cost money; ongoing repair work.
- **Verdict:** **not as the main data source.** Use the open-source parts that work well: **yt-dlp for YouTube**, **faster-whisper for transcripts** and the self-hosted **pipeline**.

### Scenario F: Free official sources only
- **How:** YouTube Data API + Instagram Graph hashtag search + TikTok Creative Center (manual).
- **Best when:** zero budget, Instagram/YouTube-focused clients.
- **Pros:** free; official, so lowest legal risk.
- **Cons:** **no TikTok search**; Instagram limited to 30 hashtags per week per account and needs Meta App Review; quotas cap the number of clients.
- **Verdict:** use as **part of** the hybrid, not alone.

### Scenario G: Buy a SaaS tool
- **How:** subscribe to Virlo or Sandcastles and use their research and scripts.
- **Best when:** a single brand or creator, no development capacity.
- **Pros:** works immediately; analysis included.
- **Cons:** monthly cost per seat; little control; generic (not tuned for Nepali / local markets); data not ours; harder to offer as our own service.
- **Verdict:** useful **benchmark** to compare our report quality against; not our platform.

### Scenario H: Hybrid on our own server (recommended)

| Platform / task | Source | Fallback |
|---|---|---|
| YouTube / Shorts search | YouTube Data API (free) | yt-dlp search (free, tested) |
| YouTube transcripts | Platform captions via yt-dlp | faster-whisper |
| Instagram hashtag / Reels | Instagram Graph API hashtag search (free, after App Review) | ScrapeCreators → Apify |
| TikTok keyword / hashtag search | ScrapeCreators | Apify (already built) |
| TikTok / Instagram transcripts | ScrapeCreators transcript endpoints | faster-whisper on downloaded audio |
| Trends | TikTok Creative Center (manual check monthly) | — |
| AI analysis | Hosted multimodal model (e.g. Gemini Flash) | Local LLM for text-only tasks (if quality is enough) |
| Pipeline, storage, scheduling, reports | **Our server** | — |

- **Why:** each job goes to the cheapest source that does it reliably; no single supplier can stop the service; all data and know-how stay with us.
- **Cost:** ~$0.45 per client per month (section 5.3), plus a ~€6–10/month server.
- **Risk control:** every source sits behind the same interface (section 7.2), so switching suppliers is a configuration change, not a rewrite.

---

## 7. Implementation model

### 7.1 Architecture

```
                         +-------------------------------+
  Client profile  -----> |  Orchestrator (Java service)  |  <--- monthly scheduler
  (topic, place,         +-------------------------------+
   language, platforms)        |            |           |
                               v            v           v
                   +----------------+ +-----------+ +-----------------+
                   | Source adapters| | Transcript| | Analysis (AI)   |
                   | (one interface)| | service   | | classify posts, |
                   +----------------+ +-----------+ | find patterns,  |
                   | YouTube API    | | captions  | | write plan      |
                   | yt-dlp         | | faster-   | +-----------------+
                   | IG Graph API   | | whisper   |          |
                   | ScrapeCreators | +-----------+          v
                   | Apify (built)  |                +-----------------+
                   | (EnsembleData, |                | Report builder  |
                   |  Bright Data)  |                | Markdown / PDF  |
                   +----------------+                +-----------------+
                               |                              |
                               v                              v
                   +--------------------------------------------------+
                   |  Database (PostgreSQL or SQLite): posts, insights,|
                   |  reports, client results, cost log                |
                   +--------------------------------------------------+
                          All running on our own server (Docker)
```

### 7.2 One common interface for all sources

Every data source is wrapped in the same Java interface, so tools can be swapped or combined:

```java
public interface ContentSource {
    String name();                                   // "scrapecreators", "apify", "youtube-api" ...
    Set<Platform> platforms();                       // TIKTOK, INSTAGRAM, YOUTUBE ...
    List<ContentItem> search(Platform p, String keywordOrHashtag, int limit);
    Optional<String> transcript(ContentItem item);   // empty if the source can't provide it
    double estimatedCostUsd(int items);              // for budgeting and the cost log
}
```

Every source returns the same **normalised content record**:

| Field | Example |
|---|---|
| platform, url, posted_at | tiktok, https://…, 2026-11-27 |
| caption, hashtags, sound | "Fun time after leg day 😂", [gym, fitnessforall], original sound |
| duration, format_hint | 29 s, video / slideshow / carousel |
| transcript | "Leg day ko pachi …" |
| signal: views, likes, comments, shares, saves | used only to rank "working" vs "not" |
| found_by | keyword "gym itahari" via scrapecreators |

The **AI analysis** adds, per post: `theme`, `format`, `hook_text`, `hook_type`, `angle`, `emotion`, `cta`, `language`, `relevance_to_client (0–1)`.

### 7.3 How "what is working" is decided (content-first)

1. Within each keyword's results, rank posts by **relative performance**: the post's engagement compared with the median of the results for that keyword. This is not compared with follower counts or account size.
2. The top ~25% count as **"working"** and the bottom ~25% as **"not working"**.
3. For each theme, format and hook type, compare how often it appears in "working" vs "not working" posts. A pattern that is much more common among the winners is **what is working**.
4. Repeated patterns across platforms and keywords get higher confidence. A single viral post is treated as a weak signal.
5. **Gaps:** topics people ask about in comments, or that searches return little content for.

The report shows **content patterns and examples** (hooks, themes, scripts), not follower or account statistics.

### 7.4 From insights to "what to post"

The AI receives the patterns, example hooks, the client profile and brand rules, and produces 8–12 post ideas. Each idea has:
- the hook line, a script or shot list, format, length and platform;
- the caption and CTA;
- **which pattern it is based on**, so every idea is traceable to evidence.

Rule in the prompt: *adapt patterns to the client; never copy a specific post.*

### 7.5 Technology

| Part | Choice |
|---|---|
| Orchestrator, adapters, reports | Java 17 (extends the existing `com.udaan.research` code) |
| yt-dlp, faster-whisper | Small Python helper services called from Java (or command line) |
| Database | SQLite to start, PostgreSQL when multiple users / clients |
| AI | Hosted multimodal model via API; prompts and schemas versioned in the repo |
| Hosting | One VPS (~€6–10/month) with Docker; scheduled monthly jobs |
| Secrets | API keys only in environment variables / server secret store |

### 7.6 Phases

| Phase | Work | Duration |
|---|---|---|
| **0. Bake-off** | Sign up for free tiers; run the same 2 topics through 4 data tools; measure (section 9) | 1 week |
| **1. Core pipeline** | `ContentSource` interface; adapters for the bake-off winner + YouTube API + Apify (refactor); database; normalised records | 1–2 weeks |
| **2. Transcripts + AI analysis** | Transcript service; AI classification of posts; pattern analysis | 1–2 weeks |
| **3. Report** | "What's working / What to post" report per client (Markdown → PDF) | 1 week |
| **4. Instagram official API** | Meta App Review; Graph hashtag adapter | 1–3 weeks (review time) |
| **5. Pilot** | Run for 2–3 real clients (e.g. a gym, a restaurant); collect feedback | 2–4 weeks |
| **6. Automation** | Monthly schedule, cost log, client results feedback loop | 1 week |

---

## 8. Example: what a client report will look like

*Illustration for "Gym, Itahari", partly based on our earlier TikTok field test (60 videos). A real report would use keyword search across all three platforms.*

**What is working**

| Pattern | Evidence | Example hook |
|---|---|---|
| Relatable gym humour (skits, "types of people") | Most common format among top posts; shared most | "That one group of boys who can't do anything alone 😭" |
| Group classes with real members (Zumba, cardio) | Above-average in both gyms that post them | "Hurry up and join our Zumba classes" |
| Offers filmed as video | Most-shared post at one gym; same offer as an image slideshow failed | "This Dashain, don't just celebrate the change, become the change" |
| Early-morning posting | Morning posts did better than others | — |

**What is not working:** stand-alone motivation quotes, image slideshows / greeting cards, captions that are only an address and phone number.

**Gap:** no useful content (tips, form, Nepali diet), so save rates are very low.

**What to post (sample of 3 of 10)**

| # | Format | Hook | Length | CTA |
|---|---|---|---|---|
| 1 | Humour skit | "Types of people at an Itahari gym at 6 am" | 20 s | "Tag the one who's always late" |
| 2 | Tip | "3 mistakes beginners make on the chest press" | 30 s | "Save this for chest day" |
| 3 | Offer video | Trainer on the gym floor announcing the Tihar offer | 20 s | "Share with your gym buddy" |

---

## 9. Bake-off: how we will choose (1 week)

**Topics:** "gym / fitness, Itahari & Nepal" and one non-gym topic (e.g. "momo / food, Dharan").

**Tools tested:** Apify, ScrapeCreators, EnsembleData, Bright Data (all have free tiers) + YouTube Data API + yt-dlp.

| Measure | How |
|---|---|
| Relevance | % of returned posts actually about the topic (manual check of 30) |
| Coverage | Results per keyword per platform; Nepali / Romanized keywords supported? |
| Transcript rate | % of posts with a usable transcript |
| Reliability | % of requests that failed or returned nothing |
| Speed | Time per keyword search |
| Cost per 100 usable posts | Spend ÷ (relevant posts / 100) |
| Effort | Hours to integrate; quality of docs |

**Decision rule:** choose the lowest **cost per 100 usable posts**, provided reliability is ≥ 95% and the tool supports TikTok keyword search with transcripts. The second-best becomes the fallback.

**Needed from the team:** free accounts at ScrapeCreators, EnsembleData and Bright Data, a Google Cloud project (YouTube API key), and an Instagram Business account + Meta developer app (for the Graph API).

---

## 10. Risks

| Risk | Mitigation |
|---|---|
| A supplier changes price or shuts down | Common interface; at least two sources per platform |
| Platforms block scraping | Use official APIs where possible; managed APIs carry the blocking problem for us |
| Legal / terms of service | Public content only; official APIs preferred; no logged-in scraping; study patterns, never repost content; legal review before selling as a service |
| AI misreads Nepali / Romanized Nepali | Test in the pilot; human review of each report; prompt examples in Nepali |
| "Working" content doesn't bring customers | Add the client's own results (DMs, calls, walk-ins) to the loop |
| Prices in this document are wrong | Several come from third-party sources; confirm during the bake-off |

---

## 11. Decisions requested

1. Approve the **content-first goal** (section 1) and the **hybrid approach** (Scenario H).
2. Approve the **1-week bake-off** and creation of the free accounts (section 9).
3. Which **platforms** matter most for our clients: TikTok, Instagram, YouTube, Facebook?
4. **Budget ceiling** per client per month (suggested: up to $2 for data + AI).
5. Should reports be **internal**, or a **product sold to clients**? (Affects legal review and report design.)

---

## 12. Evidence and sources

**Our own tests**
- Apify TikTok Scraper: 60 of 60 videos, 3 Itahari gyms, ~$0.22 (see `test-run-report-competitor-video-research.md`).
- yt-dlp 2026.11.23 on 3 Dec 2026: YouTube keyword search worked without an API key (8 results, 2.6 s); single TikTok video metadata worked; TikTok hashtag extraction reported "marked as broken"; Instagram redirected to login (tested with a placeholder post ID, so this result is indicative only).

**Prices and features** (checked 3 Dec 2026; third-party sources marked *)
- Apify TikTok Transcript Extractor pricing: <https://apify.com/clockworks/tiktok-transcript-extractor/pricing>, TikTok transcripts $1/1K: <https://apify.com/pikoulas/tiktok-transcripts>
- ScrapeCreators: <https://scrapecreators.com/tiktok-keyword-api>, <https://scrapecreators.com/tiktok-transcript-api>, pricing* <https://www.ugcroster.com/blog/scrape-creators-pricing-explained>, <https://thegtmdirectory.com/tools/scrapecreators>
- EnsembleData: <https://ensembledata.com/pricing>, units* <https://www.socialcrawl.dev/blog/best-tiktok-data-apis-2026>, <https://hikerapi.com/help/hikerapi-vs-ensembledata>
- Bright Data*: <https://www.socialcrawl.dev/blog/best-instagram-data-apis-2026>, <https://www.socialfetch.dev/compare/bright-data>
- TikTokApi: <https://github.com/davidteather/TikTok-Api>, <https://dteather.com/projects/tiktok-api/>
- yt-dlp: <https://github.com/yt-dlp/yt-dlp/releases>
- Instaloader: <https://instaloader.github.io/troubleshooting.html>, <https://scrapfly.io/blog/posts/best-open-source-instagram-scrapers>
- Crawlee: <https://crawlee.dev/python>, <https://github.com/apify/crawlee>
- YouTube Data API quota: <https://developers.google.com/youtube/v3/determine_quota_cost>
- Instagram Graph API hashtag search: <https://developers.facebook.com/docs/instagram-platform/instagram-api-with-facebook-login/hashtag-search>, <https://developers.facebook.com/docs/instagram-platform/instagram-graph-api/reference/ig-hashtag/top-media>
- TikTok Research API eligibility: <https://developers.tiktok.com/doc/research-api-faq>
- TikTok Creative Center trends: <https://ads.tiktok.com/help/article/how-to-use-trends>, <https://ads.tiktok.com/business/creativecenter/trends/home/pc/en>
- Virlo*: <https://dev.to/gretaholt/virlo-in-2026-what-it-is-what-the-api-costs-and-a-python-starter-9pd>, <https://dev.virlo.ai/docs/agent-playbook>
- Sandcastles: <https://sandcastles.ai/>, <https://creatoreconomytools.com/tool/sandcastles-ai>
- Gemini API pricing: <https://ai.google.dev/pricing>
- Whisper / speech-to-text pricing*: <https://brasstranscripts.com/blog/openai-whisper-api-pricing-2025-self-hosted-vs-managed>, <https://dev.to/jovan_chan_9500711396d4e6/faster-whisper-vs-whispercpp-vs-whisperx-2026-o29>
- Residential proxy pricing*: <https://www.proxidize.com/research/proxy-pricing-index-2026/>, <https://dataimpulse.com/blog/residential-proxy-pricing-comparison/>
- Hetzner pricing*: <https://findstack.com/resources/hetzner-price-increase-2026>, <https://www.hetzner.com/pressroom/new-cx-plans>
