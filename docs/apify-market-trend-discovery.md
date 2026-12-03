# Apify for Market Trend Discovery: What to Post, for Any Client Topic

| | |
|---|---|
| **Document** | Apify: Market Trend Discovery method, scenarios, Actor comparison and implementation model |
| **Version** | 1.0 |
| **Date** | 3 December 2026 |
| **Prepared by** | [Your name] |
| **Submitted to** | [Supervisor's name] |
| **Related** | `social-content-research-tools-comparison.md` (all tools), `tool-bakeoff-test-report.md` (open-source tests) |

---

## 1. Summary

**Question to answer for every client:** *"In my topic, what content is working right now, and what should I post?"*

**What we do not report:** competitors' follower counts or how well individual accounts are doing. Performance numbers are used **only inside the analysis**, to separate content that works from content that doesn't, always **relative to other posts on the same topic**.

**Method:** the **Market Trend Discovery** method (section 2) studies the **market** (a topic in a region), not individual competitors. It has five layers: market signals → topic content → content decoding → audience voice → recommendations.

**What we did:**
- Explored **50+ Apify Actors** (live prices pulled from Apify's store).
- **Ran 6 of them on real data** for two example topics, gym/fitness (Nepal) and momo/food (Dharan, Nepal).
- Used the results to build a complete example "What to post" output.

**Key results:**

| Finding | Detail |
|---|---|
| ✅ Every layer of the method works on Apify | All 6 test runs succeeded (sections 4–5) |
| ⚠️ **Nepal is not in TikTok Creative Center's official trend lists** | Trend Actors list 27 countries without Nepal. One Actor accepted `NP` but fell back to TikTok **Explore** data (not an official ranking) |
| ✅ **Google Trends works for Nepal** | Rising searches give strong content ideas (e.g. "dragon momo", "jhol momo near me" +90%, "shoulder workout gym" breakout) |
| ✅ **AI video breakdown works on Nepali videos** | Hook, shots, on-screen text, sound, "why it worked": $0.03 per video |
| ✅ **Comments reveal what the audience wants** | E.g. "Can I join a gym at 17?", "Where else should I try?" |
| ⚠️ Generic hashtags pull in other countries | `#momo` on Instagram returned mostly Indian posts. Use local tags (`#momonepal`, `#dharanfood`) |

**Recommended Apify setup:** **Scenario B "Standard"** (section 6), about **$1.20 per client per month** at list prices. It can drop to about $0.60 with cheaper Actors once they're tested, or to about $0.50 using our own AI for the analysis step (section 7).

**Actual spend so far** (all tests, from Apify billing): **$1.21 of the $5 free monthly credit**.

---

## 2. The Market Trend Discovery method

### 2.1 Principle

Start from the **client's market** (topic + region + language), not from a list of competitors. Find what the market is searching for, posting and responding to, decode the content that works, then turn it into ideas for the client.

### 2.2 The five layers

| Layer | Question it answers | Signal | Apify Actors (tested ✅ / candidate) |
|---|---|---|---|
| **1. Market signals** | What is the market interested in right now? What is rising? | Search trends, trending hashtags/sounds in the region | ✅ `apify/google-trends-scraper`, ✅ `automation-lab/tiktok-trends-scraper`, `data_xplorer/tiktok-trends`, `clockworks/tiktok-sound-scraper` |
| **2. Topic content** | What content exists on this topic, and which posts stand out *within the topic*? | Posts found by keyword / hashtag | ✅ `clockworks/tiktok-scraper` (search), ✅ `apify/instagram-hashtag-scraper`, `apify/instagram-search-scraper`, `streamers/youtube-scraper`, `clockworks/tiktok-hashtag-scraper` |
| **3. Content decoding** | *What* is in the winning posts? Hook, format, structure, text, sound, CTA | Video + captions + transcripts | ✅ `tubetext/video-breakdown-ai`, `clockworks/tiktok-transcript-extractor` |
| **4. Audience voice** | What do people ask, request, argue about? What's missing? | Comments | ✅ `clockworks/tiktok-comments-scraper`, `apidojo/tiktok-comments-scraper` |
| **5. Recommendations** | What should *this client* post? | Layers 1–4 + client profile | Our AI step (not an Actor) |

### 2.3 How "working" is decided (content, not accounts)

1. For each keyword or hashtag, compare each post with the **median of all posts found for that keyword**. Ignore followers and account size.
2. The top quarter = **working**; the bottom quarter = **not working**.
3. Decode both groups (layer 3). Themes, formats and hooks that appear much more often among the winners are the answer to **"what is working"**.
4. **Confidence rises** when a pattern repeats across keywords, platforms and weeks.
5. Layers 1 and 4 add **what's next** (rising searches) and **what's missing** (unanswered questions).

### 2.4 Output for each client

1. **Market pulse:** rising searches and trends in the region (layer 1)
2. **What's working:** 4–6 content patterns with example hooks (layers 2–3)
3. **What's not working:** formats to stop
4. **Audience asks:** top questions and requests (layer 4)
5. **What to post:** 8–12 ideas, each with hook, format, length, script outline, CTA, and the evidence it's based on

---

## 3. Apify Actors explored

Prices are Apify **pay-per-event list prices** (free plan) pulled from Apify's store API on 3 Dec 2026; paid plans get discounts. "Users" = total users. Tested = run in this study.

### 3.1 Layer 1: market signals

| Actor | What | Price | Users | Notes |
|---|---|---|---|---|
| **`apify/google-trends-scraper`** ✅ | Interest over time, **related & rising queries**, by region (**Nepal supported**) | $0.006 / term | 22K | Tested: 2 terms in 240 s, $0.012 |
| **`automation-lab/tiktok-trends-scraper`** ✅ | Trending hashtags / sounds / creators / videos by country & industry | $0.05 start + $0.0062 / result | 1.7K | Tested with `NP`: worked but **source = TikTok Explore**, not an official ranking. $0.112 for 10 |
| `data_xplorer/tiktok-trends` | Creative Center hashtags / videos | $0.025 start + $0.0015 / item | 2.9K | **27 countries, Nepal not included** |
| `memo23/tiktok-trends-scraper` | Trending hashtags, videos, creators | $0.005 start + $0.0015 / item | 86 | Cheap; untested |
| `clockworks/tiktok-sound-scraper` | Videos using a sound (trend tracking) | $0.005 / result | 2.8K | Untested |

### 3.2 Layer 2: topic content

| Actor | Platform | Price | Users | Notes |
|---|---|---|---|---|
| **`clockworks/tiktok-scraper`** ✅ | TikTok keyword / hashtag / profile | $0.0037 / result | 416K | Tested: 100 posts / 5 keywords in 55 s, $0.371, ~98% relevant |
| `clockworks/tiktok-hashtag-scraper` | TikTok hashtag | $0.003 / result | 23K | Untested |
| `coregent/tiktok-keyword-search-scraper` | TikTok keyword | $0.002 / result | 444 | Cheaper; untested |
| `scraping_solutions/tiktok-boolean-search-scraper-videos-hashtags` | TikTok boolean search | $0.0012 / item + $0.001 / page | 44 | Cheapest; small user base; untested |
| **`apify/instagram-hashtag-scraper`** ✅ | Instagram hashtag (posts / **reels**) | $0.0026 / result | 171K | Tested: 30 reels in 29 s, $0.078 |
| `apify/instagram-search-scraper` | Instagram keyword search | $0.0027 / result | 51K | Untested |
| `patient_discovery/instagram-search-reels` | Instagram reels by keyword (no login) | $0.002 start + $0.0025 / item | 8K | Untested |
| `scrapesmith/instagram-hashtag-scraper` | Instagram hashtag | $0.00045 / item | 1.9K | ~6× cheaper; untested |
| `streamers/youtube-scraper` | YouTube search (incl. Shorts) | $0.004 / result | 219K | Untested (YouTube is also free via official API) |
| `streamers/youtube-shorts-scraper` | YouTube Shorts by channel | $0.004 / result | 74K | Channel-based, not topic search |
| `apify/facebook-ads-scraper` | Facebook / Instagram **ads** library | $0.0058 / item | 60K | Shows what businesses *pay* to promote; untested |
| `epctex/pinterest-scraper` | Pinterest search | $0.0015 / search + $0.003 / pin | 4.5K | For visual niches (décor, fashion, food); untested |
| `apify/reddit-scraper` | Reddit posts / comments | $0.004 / post | 1.3K | For niches discussed on Reddit; low relevance for Nepal |

### 3.3 Layer 3: content decoding

| Actor | What | Price | Users | Notes |
|---|---|---|---|---|
| **`tubetext/video-breakdown-ai`** ✅ | AI watches the video: **hook (text, type, delivery), format, beat-by-beat structure, shots, on-screen text, sound role, CTA, tone, audience, "why it worked"**, transcript | $0.03 / video (+$0.01 per extra minute) | 405 | Tested on 3 Nepali videos: correct and detailed (model: Gemini Flash-Lite). Can also search by keyword itself |
| `clockworks/tiktok-transcript-extractor` | TikTok transcripts | $0.0037 / video + $0.048 / transcribed minute | 1.8K | Most top Nepali videos are music-only, so transcripts are of limited use |
| `tictechid/anoxvanzi-Transcriber` | Transcripts for TikTok / IG / FB / YouTube | $0.0018 / second + $0.008 | 2.5K | Untested |
| `tubetext/shot-by-shot-video-analysis` | Detailed storyboard | $0.2 / minute + $0.03 | 41 | Too expensive for routine use |

### 3.4 Layer 4: audience voice

| Actor | Price | Users | Notes |
|---|---|---|---|
| **`clockworks/tiktok-comments-scraper`** ✅ | $0.00125 / comment | 60K | Tested: 90 comments / 3 videos in 20 s, $0.113 |
| `apidojo/tiktok-comments-scraper` | $0.0003 / comment | 5.6K | ~4× cheaper; untested |
| Instagram: `latestComments` field | included | — | The Instagram hashtag scraper already returns recent comments per post |

---

## 4. Test runs (measured, 3 Dec 2026)

| # | Layer | Actor | Input | Output | Time | **Billed cost** |
|---|---|---|---|---|---|---|
| T1 | 2 | `clockworks/tiktok-scraper` | 5 keywords × 20 ("gym nepal", "nepali gym workout", "gym itahari", "momo dharan", "momo nepal") | 100 posts, 0 errors | 55 s | **$0.371** |
| T2 | 1 | `automation-lab/tiktok-trends-scraper` | Hashtags, country `NP`, 7 days, 10 results | 10 hashtags | 23 s | **$0.112** |
| T3 | 1 | `apify/google-trends-scraper` | "gym", "momo"; Nepal; last 3 months | Interest over time, top + rising queries | 240 s | **$0.012** |
| T4 | 2 | `apify/instagram-hashtag-scraper` | `#gymnepal`, `#momo`; reels; 15 each | 30 reels with captions, music, comments | 29 s | **$0.078** |
| T5 | 3 | `tubetext/video-breakdown-ai` | 3 top videos from T1 | 3 full breakdowns | 39 s | **$0.090** |
| T6 | 4 | `clockworks/tiktok-comments-scraper` | 3 top videos, 30 comments each | 90 comments | 20 s | **$0.113** |
| | | | | | **Total** | **$0.776** |

All 6 runs **succeeded**. One failed configuration (Google Trends `today 12-m` isn't an allowed value; fixed to `today 3-m`, not charged).

### 4.1 What each test showed

**T2: TikTok trends in Nepal.** Top trending hashtags were generic (`#viral`, `#foryou`) plus **beauty / hair** (`#hair`, `#hairstyle`, `#beauty`, `#makeup`). The data comes from TikTok Explore (`isFormalRanking: false`), so it is **useful for spotting broad trends, not niche ones**. Industry filtering needs testing.

**T3: Google Trends Nepal (strongest market signal).**

| Topic | Top searches | Rising searches |
|---|---|---|
| Momo | momo near me, momo nepal, **jhol momo**, chicken momo, shandar momo, veg momo | **dragon momo** (breakout), **sadeko momo** (breakout), bota momo budhanilkantha, kharloom momo (+2,950%), **jhol momo near me (+90%)**, magic momo, narayan dai ko momo |
| Gym | **gym girl**, gym near me, gym body, gym equipment, gym trainer, gym in kathmandu | gladiator gym, skyfit gym, **shoulder workout gym** (breakout), **chest exercises gym** (breakout), apex gym |

These give **content topics directly**: e.g. "dragon momo" and "sadeko momo" are rising dishes; people search for specific exercises ("shoulder workout", "chest exercises").

**T4: Instagram reels.** Works without login. But `#momo` returned mostly **Indian** posts (Siliguri, Delhi, Mumbai). **Use local hashtags** (`#momonepal`, `#dharanfood`, `#nepalifood`). `#gymnepal` returned Nepali content (e.g. "That one silent client in the corner 🥲 #gymmeme"). Instagram transcripts were not returned by this Actor.

**T5: AI video breakdown (example).** For the top "gym nepal" video (20 s, no speech):

| Field | AI output |
|---|---|
| Hook | Visual: creator shirtless in the gym, confident look at camera; delivered in 2.5 s |
| Structure | hook (0–2.5 s) → value: poses (2.5–13 s) → proof: back reveal (13–17 s) → payoff |
| On-screen text | "Her Demanded song🫶☝️" |
| Sound | Trending Nepali song, used as the main driver |
| Why it worked | "Trending sound + visual appeal; rhythmic pacing matched to music" |
| Language | Nepali |

The momo video was decoded as: *vlog; hook = creator in the town square introducing the shop with high energy; interview with the owner; CTA "you have to come here".* **This is the "what" we need, delivered as structured data.**

**T6: Comments (audience voice).**

| Video | Top comments (likes) | Content idea |
|---|---|---|
| Fitness coach vlog | "17 barsa mai gym jana milxa?" ("Can I join a gym at 17?") [11] | "Can teenagers go to the gym?" explainer |
| Physique video | "Ktm delivery hunxa ki nai 😂" [26], "kasari banako ho?" ("How did you build it?") | "How I built this: 3 key exercises" |
| Momo vlog (Dharan) | "Come to Dhankuta Hile for Subba sekuwa" [55], "the shop next door tastes better" [31], "you missed aalu nimki" [9] | Audience-suggested spots → a "you told us where to go" series; local food comparisons |

---

## 5. Example output: Market Trend Discovery report

*Built from tests T1–T6 plus the earlier analysis of 145 posts (`tool-bakeoff-test-report.md`, section 6). Analysis by an AI assistant (Claude) standing in for the automated step. Small sample, so treat this as a demonstration.*

### 5.1 Client: gym in Itahari

**Market pulse (Google Trends Nepal, 3 months):** "gym girl" is the top search; **specific exercises are breaking out** ("shoulder workout gym", "chest exercises gym"); local "gym near me" searches are high.

**What's working:**
1. **Short visual clips (10–20 s) to a trending Nepali song.** No speech needed; the hook is visual in the first 2–3 s.
2. **Women in fitness.** Matches the top search "gym girl" and strong TikTok results.
3. **Money / real-life angle** ("my monthly expenses", "diet expenses in Nepal").
4. **Series** ("Episode 6 | Pull workout").
5. **Local search has little competition:** a simple gym + location clip ranks well for "gym itahari".

**Not working:** gym tours, equipment showcases, motivation quotes, long tips on TikTok (saved but not spread).

**Audience asks:** "Can I join a gym at 17?", "How did you build that body?"

**What to post (6 of 10):**

| # | Idea | Based on | Hook (first 2–3 s) | Length | CTA |
|---|---|---|---|---|---|
| 1 | "Shoulder workout in 15 seconds" | Rising search "shoulder workout gym" | Trainer mid-rep + text "3 moves for round shoulders" | 15 s | "Save for shoulder day" |
| 2 | Ladies' batch to a trending Nepali song | "gym girl" top search + women-in-fitness pattern | Group move on the beat | 10–15 s | "Ladies' batch 6 am, DM us" |
| 3 | "Can you join a gym at 17?" | Comment question | Trainer looks at camera: "Yes, but…" | 20 s | "Ask your question in the comments" |
| 4 | "What a month at an Itahari gym really costs" | Money angle | Text: "Rs. X membership… but I spend Rs. Y" | 20–30 s | "Comment your monthly cost" |
| 5 | Member series "Day 1 → Day 30" | Series pattern | Split screen day 1 vs day 30 | 15–20 s | "Follow for day 60" |
| 6 | Location clip | Low local competition | "Itahari-6, Sangeet Chowk, 6 am" | 10 s | Phone number on screen |

### 5.2 Client: momo restaurant in Dharan

**Market pulse:** "jhol momo near me" +90%; **rising dishes: dragon momo, sadeko momo**; "momo near me" is the top search.

**What's working:** named-spot reviews with energy (vlog style, owner interview); **price in the hook** ("12 momos for Rs. 60"); **asking the audience** ("recommend us the best spot"); short 10–15 s teasers; "types of momo eaters" comedy (YouTube).

**Audience asks:** viewers suggest other places and dishes (sekuwa, aalu nimki), argue about which shop is better.

**What to post (6 of 10):**

| # | Idea | Based on | Hook | Length | CTA |
|---|---|---|---|---|---|
| 1 | "We tried making dragon momo" | Rising search | Cutting open a red dragon momo | 15 s | "Should we add it to the menu?" |
| 2 | Sadeko momo close-up | Rising search | Sizzle + "Sadeko momo, Dharan style" | 10 s | "Tag who you're bringing" |
| 3 | "Jhol momo near you: Dharan-X" | "jhol momo near me" +90% | Jhol pour in slow motion + location text | 10–15 s | Location + phone |
| 4 | Price hook | Price pattern | "12 momos for Rs. X?" | 10–15 s | "Share with your momo gang" |
| 5 | Owner interview | Winning vlog format | Owner: "We've been making momo since…" | 20–30 s | "Come try it" |
| 6 | "You told us: sekuwa or momo?" | Comment debates | Two plates side by side | 15 s | "Vote in the comments" |

---

## 6. Scenarios

### 6.1 Scenarios by depth (what we buy per client)

| | **A. Lite** | **B. Standard (recommended)** | **C. Full** |
|---|---|---|---|
| Layer 1: market signals | Google Trends (3 terms) | Google Trends (3 terms) + TikTok trends (shared per country) | + sound trends |
| Layer 2: topic content | TikTok search: 5 keywords × 20 | TikTok 5 × 20 + Instagram 4 hashtags × 15 | + YouTube 4 × 10 + Facebook ads 50 |
| Layer 3: decoding | Our own AI on captions | AI breakdown of top 10 videos | AI breakdown of top 20 |
| Layer 4: audience voice | — | Comments on top 5 (30 each) | Comments on top 10 |
| Best for | Small local clients, tight budget | Most clients | Bigger brands, multi-platform clients |

### 6.2 Cost per client per month (Apify list prices)

| Item | Unit price | A. Lite | B. Standard | C. Full |
|---|---|---|---|---|
| Google Trends | $0.006 / term | $0.02 | $0.02 | $0.02 |
| TikTok trends (shared by all clients in a country) | $0.05 + $0.0062 / item | — | ~$0.02 per client* | ~$0.02* |
| TikTok search | $0.0037 / post | $0.37 (100) | $0.37 (100) | $0.37 (100) |
| Instagram hashtag reels | $0.0026 / post | — | $0.16 (60) | $0.16 (60) |
| YouTube search | $0.004 / video | — | — | $0.16 (40) |
| Facebook ads library | $0.0058 / ad | — | — | $0.29 (50) |
| AI breakdown | $0.03 / video | — | $0.30 (10) | $0.60 (20) |
| Comments | $0.00125 / comment | — | $0.19 (150) | $0.38 (300) |
| Our own AI step (report writing) | estimate | ~$0.05 | ~$0.05 | ~$0.10 |
| **Total per client / month** | | **≈ $0.44** | **≈ $1.11** | **≈ $2.10** |

\* One TikTok trends run (20 items ≈ $0.17) per country per week can serve every client in that country.

| Clients | A. Lite | B. Standard | C. Full |
|---|---|---|---|
| 1 | $0.44 | $1.11 | $2.10 |
| 4 (fits in free $5 credit) | $1.76 | $4.44 | $8.40 |
| 10 | $4.40 | $11.10 | $21.00 |
| 50 | $22 | $56 | $105 |

Paid Apify plans add volume discounts (TikTok scraper drops to ~$1.70 / 1,000 at higher tiers), so 10+ clients cost less than shown.

### 6.3 Scenarios by client situation (cases)

| Case | Example | Problem | How the method adapts |
|---|---|---|---|
| **1. Local business, small market** | Gym in Itahari | Few local posts; local keyword results are thin (median ~3K views) | Mix **local** keywords (place names) with **national** ones ("gym nepal") for patterns; Google Trends for "near me" demand; local posts mainly prove that **presence alone ranks** |
| **2. National topic, lots of content** | "Momo Nepal", "Nepali fashion" | Too much content; viral outliers distort | Rank only within keyword; require patterns to repeat across 3+ keywords; cap results at 20–30 per keyword |
| **3. New or niche topic, little content** | Physiotherapy clinic, solar panels | Few posts in Nepal | Search **neighbouring markets** (India, global English) for formats; Google Trends + comments for local demand; mark ideas as "untested locally" |
| **4. Non-visual / service business** | Insurance, consultancy, education | Few short videos; mostly talking | Add `apify/facebook-ads-scraper` (what competitors *pay* to promote) and YouTube; decode talking-head hooks via transcripts |
| **5. Trend-driven client** | Fashion, beauty, cafés | Trends change weekly | Weekly Layer 1 run (TikTok trends + sounds, shared); monthly Layers 2–4 |
| **6. Region not covered by trend tools** | **Nepal** on TikTok Creative Center | Official trend lists missing | Use Google Trends (Nepal supported) + TikTok Explore trends + our own keyword search as the trend signal |
| **7. Instagram-first client** | Salons, boutiques | Generic hashtags pull other countries | Local hashtags only (`#kathmandusalon`, `#dharanfood`); add `apify/instagram-search-scraper` |

---

## 7. Choosing the best option (cost vs performance)

### 7.1 Within Apify: list-price Actors vs cheaper alternatives

| Layer | Tested choice (reliable) | Cheaper candidate | Saving | Decision |
|---|---|---|---|---|
| TikTok search | `clockworks/tiktok-scraper` $0.0037 | `coregent/tiktok-keyword-search-scraper` $0.002 | −46% | Test in Round 2; keep clockworks as default (416K users, proven) |
| Instagram hashtag | `apify/instagram-hashtag-scraper` $0.0026 | `scrapesmith/instagram-hashtag-scraper` $0.00045 | −83% | Test |
| Comments | `clockworks/tiktok-comments-scraper` $0.00125 | `apidojo/tiktok-comments-scraper` $0.0003 | −76% | Test |
| Trends | `automation-lab/tiktok-trends-scraper` | `memo23/tiktok-trends-scraper` ($0.005 start) | −80% on start fee | Test with `NP` |
| Google Trends | `apify/google-trends-scraper` $0.006 | `khadinakbar/google-trends-scraper` $0.003 | −50% | Low impact (already cheap) |
| AI decoding | `tubetext/video-breakdown-ai` $0.03 | **Our own AI** (Gemini Flash-class, ~$0.005/video est.) | ~−80% | Use tubetext first (ready, rich schema); move to our own AI when volume > ~20 clients |

With all cheaper options validated, **Standard** drops from about **$1.11 to about $0.50–0.60 per client per month**.

### 7.2 Apify vs non-Apify tools (same Standard workload)

| Option | Approx. cost / client / month | Performance | Trade-off |
|---|---|---|---|
| **Apify Standard (list price)** | ~$1.11 | ✅ Tested end-to-end, all 4 layers, all succeeded | Easiest; already working |
| **Apify Standard (cheaper Actors + own AI)** | ~$0.50–0.60 | To verify | Some low-user Actors; more testing |
| ScrapeCreators + own AI | ~$0.45–0.65 (est.) | Not yet tested | No trend / Google Trends layer; we build decoding |
| EnsembleData / Bright Data + own AI | ~$0.60+ (est.) | Not yet tested | Subscription (EnsembleData) or enterprise setup (Bright Data) |
| Self-hosted open source | ~$2–18+ (proxies, server, maintenance) | ❌ TikTok/Instagram blocked in our tests | Only YouTube works free |
| SaaS (Virlo, Sandcastles) | $49+ flat | Not tested | No Nepali focus; not our data |

**Conclusion:**
- **Apify is the only option tested across all five layers.** It is the best **performance** choice today, and cost-competitive once the cheaper Actors and our own AI are adopted.
- ScrapeCreators may be slightly cheaper for raw content collection (layer 2) and should be tested in Round 2. Apify would still supply layers 1, 3 and 4.

---

## 8. Implementation model on Apify

### 8.1 Flow

```
Client profile (topic, region, language, platforms, brand notes)
   |
   |  Our Java service (extends com.udaan.research)
   v
1. Expand topic -> keywords + local hashtags (AI, incl. Nepali / Romanized)
2. Layer 1  -> apify/google-trends-scraper (geo=NP)            [monthly]
             -> automation-lab/tiktok-trends-scraper (NP)       [weekly, shared]
3. Layer 2  -> clockworks/tiktok-scraper (searchQueries)
             -> apify/instagram-hashtag-scraper (local tags, reels)
4. Rank within each keyword -> top 10 "working", bottom 10 "not working"
5. Layer 3  -> tubetext/video-breakdown-ai (top 10 + bottom 5 for contrast)
6. Layer 4  -> clockworks/tiktok-comments-scraper (top 5 x 30)
7. Synthesis -> AI writes "Market pulse / Working / Not working / Asks / What to post"
8. Store everything (database) -> report (Markdown/PDF) -> client
```

### 8.2 Apify features to use

| Feature | Use |
|---|---|
| **Tasks** | One saved input per client per Actor (e.g. "gym-itahari / tiktok-search") so runs are repeatable |
| **Schedules** | Weekly trend runs; monthly client runs |
| **Webhooks** | Tell our service when a run finishes, then start the next step |
| **Datasets API** | Fetch results into our database |
| **Cost caps** | `maxItems` + `maxTotalChargeUsd` on every run (already in our code; minimum $0.50) |
| **Usage API** | Monthly spend check (used in this study to get real costs) |

### 8.3 Example inputs (as tested)

```json
// Layer 1: Google Trends (Nepal)
{"searchTerms": ["gym", "momo"], "geo": "NP", "timeRange": "today 3-m"}

// Layer 1: TikTok trends (Nepal; falls back to Explore)
{"trendType": "hashtag", "countryCode": "NP", "period": 7, "maxResults": 20}

// Layer 2: TikTok topic search
{"searchQueries": ["gym nepal", "gym itahari"], "searchSection": "/video", "resultsPerPage": 20,
 "shouldDownloadVideos": false, "shouldDownloadSubtitles": false}

// Layer 2: Instagram reels by local hashtag
{"hashtags": ["gymnepal", "itaharigym"], "resultsType": "reels", "resultsLimit": 15}

// Layer 3: AI breakdown of chosen videos
{"urls": ["https://www.tiktok.com/@.../video/..."], "outputLanguage": "English", "includeTranscript": true}

// Layer 4: comments
{"postURLs": ["https://www.tiktok.com/@.../video/..."], "commentsPerPost": 30, "maxRepliesPerComment": 0}
```

### 8.4 Build phases

| Phase | Work | Duration |
|---|---|---|
| 1 | Generalise current Java code: one runner for any Actor + saved inputs per layer | 3–4 days |
| 2 | Ranking within keyword; selection of top/bottom posts | 2 days |
| 3 | Layer 3 + 4 integration; database tables for posts, breakdowns, comments | 1 week |
| 4 | Synthesis prompt + report template ("What to post") | 1 week |
| 5 | Pilot with 2–3 clients (gym, restaurant, one service business) | 2–4 weeks |
| 6 | Round 2: test cheaper Actors and ScrapeCreators; switch where quality holds | 1 week |

---

## 9. Risks and limits

| Risk | Mitigation |
|---|---|
| Nepal missing from official TikTok trend lists | Google Trends + Explore trends + own keyword search (Case 6) |
| Generic hashtags pull other countries | Local hashtags; filter by language / location words |
| Low-user Actors may break or change price | Default to high-user Actors; cheaper ones only after testing; keep a backup per layer |
| AI breakdown errors (e.g. misreads Nepali text) | Spot-check; contrast "working" vs "not working" so single errors matter less |
| Views ≠ customers | Track client results (DMs, calls, visits) to confirm which patterns convert |
| Terms of service / privacy | Public data only; study patterns, never copy or repost; personal data not reported |
| API token exposure | The current Apify token was shared in a chat during testing: **rotate it** |

---

## 10. Decisions requested

1. Approve **Market Trend Discovery** as the standard method for all clients.
2. Approve **Scenario B (Standard)** on Apify, about $1.11 per client per month, or about $0.55 after Round 2 optimisation.
3. Approve **Round 2 tests**: cheaper Apify Actors (section 7.1) and ScrapeCreators for layer 2.
4. Choose **2–3 pilot clients** (suggested: a gym, a restaurant, a service business).
5. Approve a paid Apify plan once there are more than ~4 clients (beyond the free $5 credit).

---

## Appendix A: Evidence files (`research-output/bakeoff/apify/`, not committed)

| File | Test |
|---|---|
| `../apify_tiktok_search.json` | T1 TikTok keyword search (100 posts) |
| `tiktok_trends_NP.json` | T2 TikTok trends, Nepal |
| `google_trends_NP.json` | T3 Google Trends, Nepal |
| `instagram_hashtag_reels.json` | T4 Instagram hashtag reels |
| `video_breakdown_ai.json` | T5 AI video breakdowns |
| `tiktok_comments.json` | T6 Comments |

## Appendix B: Actual Apify spend (from Apify billing API)

| Date | Run | Billed |
|---|---|---|
| 2 Dec | TikTok scraper: placeholder + hashtag test (32 items) | $0.119 |
| 2 Dec | TikTok scraper: Gymshark + hashtag (20) | $0.075 |
| 2 Dec | TikTok scraper: Itahari username check (3) | $0.012 |
| 2 Dec | TikTok scraper: Itahari gyms (60) | $0.223 |
| 3 Dec | T1–T6 (this document) | $0.776 |
| | **Total** | **$1.205 of $5.00** |

*Earlier documents estimated about $0.30 for the 2 December runs; the billed amount was $0.43. Billed figures above are the reliable ones.*
