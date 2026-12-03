# Tool Test Report (Bake-off Round 1): Social Content Research

| | |
|---|---|
| **Document** | Test report: tools for topic-based social content research |
| **Version** | 1.0 |
| **Test date** | 3 December 2026 |
| **Prepared by** | [Your name] |
| **Submitted to** | [Supervisor's name] |
| **Related documents** | `social-content-research-tools-comparison.md` (tool comparison and implementation model), `test-run-report-competitor-video-research.md` (earlier Apify test) |

---

## 1. Summary

The goal is to answer **"what is working, and what should I post?"** for any client topic. We tested which tools can actually deliver the content (posts found by **topic**, plus their words and text) for two example client topics:

- **Topic 1: Gym / fitness in Nepal** (keywords: "gym nepal", "nepali gym workout", "gym itahari")
- **Topic 2: Momo / food in Dharan & Nepal** (keywords: "momo dharan", "momo nepal")

**Tested: 8 tools / methods.**

| Result | Tools |
|---|---|
| ✅ **Works well** | **Apify** TikTok keyword search; **yt-dlp** for YouTube search + subtitles; **YouTube's own Nepali captions** |
| ⚠️ **Works partly** | yt-dlp for TikTok (single videos only, no topic search); **faster-whisper** (fast, but Nepali transcripts unusable) |
| ❌ **Blocked / failed** | **TikTokApi** (detected as a bot); **Instaloader** (Instagram requires login) |
| ❓ **Could not verify** | TikTok Creative Center (page needs a full browser / login) |
| ⏸ **Not run: need accounts** | ScrapeCreators, EnsembleData, Bright Data, YouTube Data API, Instagram Graph API |

**Main conclusions:**

1. **Self-hosted open-source scrapers cannot discover TikTok or Instagram content** from our machine without proxies or logged-in accounts. This confirms the recommendation to use a **paid API for TikTok/Instagram**, not self-hosted scrapers.
2. **Open-source tools work for YouTube** (search + metadata + subtitles, free).
3. **Transcripts are less useful than expected for Nepali content.** Most top TikTok videos in these topics are music + visuals with little speech; only 12% had subtitles. Whisper transcribed Nepali badly. **Captions, on-screen text and video understanding by a multimodal AI matter more than transcripts.** YouTube's own Nepali captions are good.
4. **The full process works end to end.** From 145 posts found by topic, we produced a "What's working / What to post" result for both topics (section 6).
5. **Cross-topic finding:** **price / money hooks** ("Rs. 60 momo", "my monthly expenses", "$0 vs $10,000 gym") won in **both** topics and on **both** platforms.

**Cost of this round:** about **$0.37** (Apify). All other tests were free. Total project spend so far: **about $0.67** of the $5 monthly credit.

---

## 2. Test setup

| Item | Value |
|---|---|
| Machine | Windows 11, Python 3.12, Java 17, ffmpeg 8.0; no proxy; no logged-in social accounts |
| Isolation | Open-source tools installed in a separate Python environment (not in the project) |
| Topics | 2 (gym/fitness; momo/food), 5 TikTok keywords, 3 YouTube searches |
| Data saved in | `research-output/bakeoff/` (not committed: contains third-party public data) |
| Downloaded audio | Used only for the transcription test, then **deleted** |

**Measures used** (from section 9 of the comparison document): results returned, relevance, freshness, transcript/subtitle availability, speed, cost, reliability.

---

## 3. Results per tool

### 3.1 Apify: TikTok keyword search ✅

| Measure | Result |
|---|---|
| Input | 5 keywords × 20 results (`searchQueries`, video section) |
| Results | **100 of 100**, no errors |
| Time | **58 s** for all 5 keywords |
| Cost | **≈ $0.37** |
| Relevance | **~98%** on topic (1 off-topic video: a Karachi gym video in "gym itahari") |
| Freshness | "gym nepal" all from 2026; "momo dharan" Nov 2025 – Dec 2026; broad keywords include older viral posts (2022+) |
| Subtitles | **12 of 100** had TikTok subtitles |
| Extra AI fields | `aiVideoDescription`, `aiVideoSummary`, `transcriptionLink` fields exist but were **empty** for all videos |

**Verdict:** reliable topic discovery for TikTok, with good relevance for Nepali keywords. Fallback option, proven.

### 3.2 yt-dlp: YouTube search + subtitles ✅ (free)

| Measure | Result |
|---|---|
| Input | 3 searches × 15 results, metadata + subtitles (no video download) |
| Results | **42 videos** (+3 search entries) |
| Time | **156 s** (including subtitle download) |
| Cost | **$0** (no API key) |
| Subtitles | **32 of 42 (76%)**; Nepali (`ne`), Hindi and English auto-captions |
| Caption quality | **Nepali auto-captions readable and correct** (e.g. a coach explaining arm muscles) |
| Relevance | ~86% (off-topic examples: a Japan gym video, an English fitness channel, a chocolate mukbang) |
| Freshness | **Weak**: plain search returned mostly long videos from 2017–2023, not recent Shorts |

**Verdict:** good free source for YouTube. Use the **official YouTube Data API** for discovery, because it can filter by **short duration** and **publish date**, which fixes the freshness problem. Use yt-dlp for subtitles.

### 3.3 yt-dlp: TikTok ⚠️

| Test | Result |
|---|---|
| Single video by URL (metadata + audio) | ✅ 5 of 5 in **17 s**, free |
| Hashtag page (topic discovery) | ❌ "marked as broken", no results |

**Verdict:** useful **after** a paid API has found the videos (e.g. to fetch audio or details for free), but cannot find videos by topic.

### 3.4 TikTokApi (open source, headless browser) ❌

| Test | Chromium | WebKit |
|---|---|---|
| Browser session | ✅ created (14 s) | ✅ created (14 s) |
| Hashtag `#gymnepal` | ❌ "TikTok returned an empty response. They are detecting you're a bot" | ❌ same |
| Trending | ❌ 0 videos | ❌ 0 videos |

**Verdict:** **does not work without residential proxies** (and possibly a visible browser). Not viable as a main source; would add proxy cost and maintenance.

### 3.5 Instaloader (open source, Instagram) ❌

| Test | Result |
|---|---|
| Hashtag `#gymnepal`, no login | ❌ 404 Not Found from Instagram's tag endpoint |
| Public profile `planet_fitness_itahari`, no login | ❌ "Redirected to login page" (login required) |

**Verdict:** Instagram requires a logged-in account. Scraping with our own accounts risks bans. **Not used.** Use the **Instagram Graph API** (official) or a paid API instead.

### 3.6 faster-whisper (self-hosted speech-to-text) ⚠️

Model `small`, CPU, int8, 5 TikTok videos:

| Audio length | CPU time | Detected language | Result |
|---|---|---|---|
| 58 s | 32.7 s | Nepali (0.93) | Mixed Devanagari/Latin text, **mostly nonsense** |
| 25 s | 3.1 s | Nepali (0.66) | Song lyrics, partly wrong |
| 21 s | 3.0 s | Hindi (0.47) | Song lyrics |
| 15 s | 1.2 s | English (0.36) | Empty (music only) |
| 53 s | 2.3 s | Chinese (0.22, wrong) | Empty (music only) |

**Verdict:** fast and free, but **Nepali / Romanized-Nepali speech quality is not usable** with the small model, and many videos only contain music. A larger model may help (to test on a server); for now, prefer **platform captions** and **multimodal AI** that watches the video.

### 3.7 TikTok Creative Center (trends) ❓

The pages are rendered by JavaScript, so a simple fetch only returned an empty page shell; TikTok's help article says to **log in** first. **Whether Nepal is a selectable region is still unconfirmed.** Action: check manually in a browser with a TikTok for Business login (5 minutes).

### 3.8 Not run: account needed ⏸

| Tool | What is needed | Free allowance |
|---|---|---|
| ScrapeCreators | Sign-up → API key | 100 free credits |
| EnsembleData | Sign-up → API token | 50 units/day trial |
| Bright Data | Sign-up → API token | 5,000 records/month |
| YouTube Data API | Google Cloud project → API key | 10,000 units/day |
| Instagram Graph API | Instagram Business account + Meta developer app + App Review | Free (30 hashtags/week) |

These are the **most important candidates** (section 5.3 of the comparison document). They will be tested in **Round 2** once the accounts exist. Test scripts are ready to reuse.

---

## 4. Comparison table (measured)

| Tool | Finds content by topic? | Results | Speed | Cost (this test) | Relevance | Words/text available | Works from our server? |
|---|---|---|---|---|---|---|---|
| **Apify** (TikTok) | ✅ | 100/100 | 58 s / 100 | $0.37 | ~98% | Captions 100%, subtitles 12% | ✅ |
| **yt-dlp** (YouTube) | ✅ | 42 | 156 s / 42 | $0 | ~86% | Titles 100%, subtitles 76% | ✅ |
| **yt-dlp** (TikTok) | ❌ (URL only) | 5/5 by URL | 17 s / 5 | $0 | n/a | Captions | ✅ (by URL) |
| **TikTokApi** | ❌ blocked | 0 | n/a | $0 | n/a | n/a | ❌ needs proxies |
| **Instaloader** | ❌ login | 0 | n/a | $0 | n/a | n/a | ❌ needs login |
| **faster-whisper** | n/a | 5 transcribed | 0.06–0.56 × real time | $0 | n/a | Nepali **poor** | ✅ |
| **Creative Center** | ❓ | n/a | n/a | $0 | n/a | n/a | ❓ needs browser/login |
| ScrapeCreators / EnsembleData / Bright Data / YouTube API / IG Graph | Round 2 | | | | | | |

---

## 5. What the results change in the plan

| Earlier assumption | Test result | Change |
|---|---|---|
| Self-hosted scrapers could cover TikTok/Instagram cheaply | Both blocked from our machine | **Confirmed:** use a paid API for TikTok/Instagram discovery; self-host only the pipeline, YouTube and analysis |
| Transcripts are the main source of "what is said" | Only 12% of TikTok videos had subtitles; Whisper fails on Nepali | **Changed:** analyse **captions + video frames / on-screen text with a multimodal AI** for the top posts; use transcripts only when available (YouTube captions, platform subtitles) |
| YouTube search via yt-dlp is enough | Results old and long-form | **Changed:** use the **YouTube Data API** (filters for Shorts and recent dates); yt-dlp for subtitles |
| Keyword search returns relevant content | ~98% relevant on TikTok | **Confirmed;** add a relevance filter for the few off-topic results |
| Apify is only a fallback | Fast and reliable for topic search | **Unchanged:** proven fallback; Round 2 decides the main source by cost per 100 usable posts |

---

## 6. End-to-end demonstration: "What's working / What to post"

*Method: posts ranked against the **median of the same keyword's results** (not followers). Top performers vs bottom performers compared by theme, format, hook, length and CTA. Analysis of the 145 posts was done by an AI assistant (Claude) in this session, standing in for the automated AI step. This is a demonstration on a small sample, not final client advice.*

### 6.1 Topic 1: Gym / fitness (Nepal)

**What is working**

| Pattern | Evidence (score = views ÷ keyword median) |
|---|---|
| **Short personality clips (9–20 s)** with a trending Nepali song | 29×, 8.2×, 7.2×, 3.1× ("gym nepal"); longer gym tours / promos 47–83 s scored 0.1–0.4× |
| **Women in fitness** ("gym girl", ladies' dance fitness, women doing pull-ups / muscle-ups) | 9.2× (ladies' dance fitness), 8.2×, 7.2×, 3.7×, 2.6× |
| **Money / relatable life angle** | "💰 My monthly expenses" 9.6×; YouTube "Diet expenses in Nepal" 2.6×; "$0 vs $10,000 gym memberships" 151× |
| **Series / episodes** | "Episode 6 \| Pull workout" 10.5× |
| **Experiments / comparisons** (YouTube) | "Bands vs weights: I tested both for 30 days" 10× |
| **Local search ("gym itahari"): simply showing the gym + location works** because there's little competition | Power Gym location clips 90×, 6×, 4.2×; "Admission opening soon" 6.9× (keyword median is only ~3,150 views) |

**What is not working**

| Pattern | Evidence |
|---|---|
| Gym tours, equipment showcases, sponsor thank-yous | 0.1–0.3× |
| Long how-to tips (30–60 s) on TikTok | 0.1–0.5× views, **but** saved 2–4× more often than average (0.6–1.3% save rate). They're kept, not spread |
| Motivation quotes ("Your only competition is…", "Train insane…") | 0.2× |
| Long Nepali tutorials on YouTube (5–16 min) | 0.0–0.4× |

**What to post (gym client)**

| # | Idea | Format | Length | Hook | CTA |
|---|---|---|---|---|---|
| 1 | "What a month at the gym really costs in Itahari" | Talking + text on screen | 20–30 s | "Gym membership in Itahari: Rs. X. But here's what I actually spend…" | "Comment your monthly gym cost" |
| 2 | Ladies' batch energy clip | Members, trending Nepali song | 10–15 s | First 2 s: group move on the beat | "Ladies' batch 6 am, DM to join" |
| 3 | "Day X of [member]'s transformation" | Series (one per week) | 15–20 s | "Day 1 vs Day 30" | "Follow to see day 60" |
| 4 | Quick tip, built to be saved | Text-on-screen tip | 15–20 s | "Stop doing side raises like this" | "Save this for shoulder day" |
| 5 | Experiment / comparison | Two-part video | 20–30 s | "Machine vs free weights for 30 days: we tested it" | "Which one do you prefer?" |
| 6 | Local presence clip | Gym + location text | 10–15 s | "Itahari-6, Sangeet Chowk: 6 am crowd" | Phone number on screen |

### 6.2 Topic 2: Momo / food (Dharan & Nepal)

**What is working**

| Pattern | Evidence |
|---|---|
| **Named local spot + honest review** | "Durga MoMo Pasal, Ratna Chowk" 11.8×; "One of my favorite places in Dharan" 4.5× |
| **Price in the hook** | "Only Rs. 60 for 12-piece momo" 2.5×; "$0.80 momo" 4.5×; "Rs. 10 per plate, tomorrow only" (most-shared, 2.4% share rate) |
| **Ask the audience / debate** | "Recommend us the best local spots for momo" 5.4×; "Is momo Chinese or Nepali?" 2.0× |
| **Very short teasers** (11–12 s) on broad keywords | 5.4×, 4.5× |
| **Comedy / "types of people"** (YouTube) | "Types of momo eaters" 43×; "Nepali and Momo" (comedy) 164× |
| **Folding / how-to** (YouTube) | Folding tutorials 40×, 36× |

**What is not working**

| Pattern | Evidence |
|---|---|
| Long food hunts (3 min+) on TikTok | 0.3× |
| Plain "best buff momo" with no hook or story | 0.0–0.1× |
| Recipes on TikTok | Average or low views, **but highest save rates (1.4–1.9%)**. Good for saves, not reach |

**What to post (momo restaurant client)**

| # | Idea | Format | Length | Hook | CTA |
|---|---|---|---|---|---|
| 1 | Price-first hook | Close-up of plate + price text | 10–15 s | "12 momos for Rs. X in Dharan?" | "Tag who you're bringing" |
| 2 | One-day deal | Staff announcing on camera | 15 s | "Tomorrow only: Rs. X per plate" | "Share with your momo gang" |
| 3 | Debate | Owner asks the question | 10–15 s | "Jhol momo or fried momo: which is real Dharan style?" | "Vote in the comments" |
| 4 | "Types of momo eaters" skit | Staff / friends skit | 20–30 s | "The one who only drinks the jhol…" | "Tag yourself" |
| 5 | Save-worthy recipe | Achar / jhol recipe | 30–45 s | "Our jhol recipe, finally" | "Save it, then come taste ours" |
| 6 | Customer reaction | Real customers' first bite | 10–15 s | "First bite reaction at [shop name]" | Location on screen |

### 6.3 Patterns across both topics

1. **Price / money hooks** win in both topics, on both platforms.
2. **Short (10–20 s) beats long** on TikTok; long-form only works on YouTube when it's entertainment (comedy, challenges, comparisons).
3. **Asking the audience** (recommend, debate, tag) gets reach and shares.
4. **Useful content (tips, recipes) gets saved, not spread.** Plan it for saves and trust, not reach.
5. **Promotional / facility-only content underperforms** in national searches but works in very local searches with little competition.

---

## 7. Conclusions and recommendation

1. The **hybrid model** from the comparison document is **confirmed by testing**: self-host the pipeline, analysis and YouTube; use a paid API for TikTok/Instagram discovery; Apify as fallback.
2. **Do not invest in self-hosted TikTok/Instagram scrapers** (TikTokApi, Instaloader): both are blocked without proxies or accounts.
3. **Shift analysis from transcripts to multimodal AI** (captions + video frames + on-screen text) for top posts; use platform captions where available.
4. **Use the YouTube Data API** for discovery (Shorts and date filters), yt-dlp for captions.
5. The **output format works**: the same process produced specific, evidence-based post ideas for two very different clients.

---

## 8. Next steps (Round 2)

| # | Action | Owner | Needed |
|---|---|---|---|
| 1 | Create free accounts: ScrapeCreators, EnsembleData, Bright Data | [Team] | Email sign-up |
| 2 | Create a Google Cloud project + YouTube Data API key | [Team] | Google account |
| 3 | Instagram Business account + Meta developer app; start App Review | [Team] | 1–3 weeks review |
| 4 | Manual check: TikTok Creative Center regions (is Nepal listed?) | [Team] | TikTok for Business login |
| 5 | Re-run the same 5 keywords on the new tools; compare cost per 100 usable posts | Developer | Keys from 1–2 |
| 6 | Test a multimodal AI on 10 top videos (hook, on-screen text, format) | Developer | AI API key |
| 7 | **Rotate the Apify API token** (it was shared in a chat during testing) | [Team] | Apify Console |

---

## Appendix A: Evidence files (`research-output/bakeoff/`)

| File | Contents |
|---|---|
| `apify_tiktok_search.json` | 100 TikTok posts from 5 keyword searches |
| `youtube/*.info.json`, `youtube/*.vtt` | 42 YouTube videos' metadata; 67 subtitle files |
| `tiktok_audio/*.info.json`, `tiktok_audio/whisper.json` | yt-dlp metadata and faster-whisper results for 5 TikTok videos (audio deleted) |

## Appendix B: Tool versions

| Tool | Version |
|---|---|
| yt-dlp | 2026.11.23 |
| TikTokApi | 7.3.6 (Playwright 1.65.3; Chromium and WebKit) |
| Instaloader | 4.16.1 |
| faster-whisper | 1.2.1 (model `small`, CPU, int8) |
| Apify Actor | `clockworks/tiktok-scraper` |
