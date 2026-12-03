# Test Scenario: "Nebula Gym" Wants More Female Members



---

## 1. Result in one page

**Question:** Can we automatically find social videos for a client's topic, have AI **watch** them, and tell the client **what to create**?

**Answer: Yes, it works.** The full process ran in about **6 minutes** of machine time and cost **$0.87** (billed by Apify). It produced specific, evidence-based content ideas for Nebula Gym. **Two weaknesses must be handled** (section 6):

1. The AI's **"why it worked"** text is unreliable. It praises videos that failed, so **we decide what works by comparing winners with losers**, not by trusting this field.
2. **High views can come from the wrong audience.** The most-viewed women's-gym dance videos got comments mostly from men. **Comments must be checked** to see who is actually watching.

| Step | What happened | Time | Billed cost | Quality |
|---|---|---|---|---|
| 1. Market signals (Google Trends Nepal) | Demand for "zumba near me", "how to lose weight", "low calorie foods" (breakout) | 2–5 min | $0.024 | ⚠️ Niche terms ("ladies gym", "gym girl") have too little search volume in Nepal |
| 2a. Find TikTok videos by topic | 60 videos from 4 searches | 38 s | $0.223 | ✅ ~92% relevant (5 foreign videos) |
| 2b. Find Instagram Reels by hashtag | 45 reels from 3 hashtags | 46 s | $0.117 | ⚠️ ~67% relevant (`#ladiesgym` is global) |
| 3. Rank within each search; pick 8 winners + 3 losers | Done | instant | $0 | ✅ |
| 4. AI watches 11 videos | Hook, structure, shots, on-screen text, sound, CTA | 85 s | $0.330 | ✅ Descriptions accurate (verified 3); ❌ "why it worked" unreliable |
| 5. Comments on top 5 videos | 139 comments | 57 s | $0.174 | ✅ Very useful: reveals audience and requests |
| 6. Human verification | 3 videos checked frame by frame + audio | ~15 min | $0 | 2 fully correct, 1 partly wrong |
| 7. Recommendations | 10 ideas + 4-week plan for Nebula Gym | — | — | ✅ Each idea tied to evidence |
| **Total** | | **~6 min machine + ~30 min review** | **$0.868** | |

---

## 2. The client

| Field | Value |
|---|---|
| Name | Nebula Gym (example client) |
| Goal | Attract **female** members |
| Location | **Assumed: Itahari, Nepal** (not given; change keywords if different) |
| Language | Nepali, Romanized Nepali, English |
| Platforms | TikTok, Instagram |
| What we report | **Content that works** (themes, formats, hooks). Not competitors' followers or account stats |

---

## 3. Step-by-step run

### Step 1: Market signals: what are people searching for? (Google Trends, Nepal, last 3 months)

**Actor:** `apify/google-trends-scraper` · **Input:** terms "ladies gym", "zumba", "weight loss", "gym girl", geo `NP`.

| Term | Top searches | Rising |
|---|---|---|
| **zumba** | **zumba near me** (100), zumba dance (58), **zumba classes near me** (43) | — |
| **weight loss** | **how to lose weight** (100), weight loss food (34), weight loss exercise (32), smoothie recipes for weight loss (28), weight loss diet plan (17) | **low calorie foods for weight loss (breakout)**, weight loss medication (+80%), weight loss foods (+40%) |
| ladies gym | *no data* (too few searches) | — |
| gym girl | *no data this run* | — |

**Takeaway:** women in Nepal search for **local Zumba classes** and **weight-loss help (especially food)**. "Ladies gym" isn't a search term people use.

**Cost:** $0.024 · **Time:** 2–5 min (the slowest step).

### Step 2: Find videos on the topic

**TikTok:** `clockworks/tiktok-scraper`, searches "nepali gym girl", "ladies gym nepal", "women fitness nepal", "female workout nepali", 15 each = **60 videos**, 38 s, $0.223.

**Instagram:** `apify/instagram-hashtag-scraper`, reels for `#nepaligymgirl`, `#fitnessnepal`, `#ladiesgym`, 15 each = **45 reels**, 46 s, $0.117.

**Relevance check:**

| Source | Relevant | Off-target examples |
|---|---|---|
| TikTok | ~55 of 60 (92%) | A Kenyan / Somali spin-class video (1.9M views), Afghan and Ethiopian gym videos |
| Instagram `#fitnessnepal`, `#nepaligymgirl` | ~30 of 30 | — |
| Instagram `#ladiesgym` | ~0 of 15 | Doha, Indian gyms |

**Lesson:** use **Nepal-specific keywords and hashtags**, and add an automatic **location / language filter**.

### Step 3: Rank and select (content-first)

Each video was compared with the **median views of its own search** (not followers). Selected for AI viewing:

| | Video | Score vs search median |
|---|---|---|
| Winner | She Power Fitness: woman dancing, "Dance, sweat, smile & repeat! Join our women-only dance fitness classes" | 9.9× |
| Winner | Women doing unassisted pull-ups: "of course she's not sani (small) anymore 😉" | 9.8× |
| Winner | Postpartum exercises "for the mums who don't know what to do" (87 s) | 7.2× |
| Winner | "Womanhood": woman flexing in gym (9 s) | 7.2× |
| Winner | She Power: "Aaja ko plan kya hai? Plan: SHE POWER FITNESS join garne" | 6.7× |
| Winner | She Power: "Dance like nobody's watching…" (11 s) | 6.2× |
| Winner | "Hajurko thighs target garna yo 3 exercises": thigh tutorial (13 s) | 3.4× |
| Winner | Ladies' spin class, Boost Fitness (later found to be **Kenyan**) | 11.6× |
| Loser | She Power: "POV: You joined a female-only gym and found your second home" | 0.4× |
| Loser | Divine Diva Fitness: "Female only gym 🎀" montage + location | 0.7× |
| Loser | Miss Universe Nepal contestants' workout recap at Rage Fitness | 0.1× |

### Step 4: AI watches the videos

**Actor:** `tubetext/video-breakdown-ai` (uses a Gemini Flash-Lite model) · 11 videos, 85 s, **$0.330** ($0.03 each).

What the AI returned (summary):

| Video | Hook (first seconds) | Format | On-screen text | Sound | CTA |
|---|---|---|---|---|---|
| Thigh tutorial (W) | "LADIES!" + "DO THIS!"; problem hook, 3.7 s | Tutorial, 6 shots, fast cuts (23/min), green highlight on muscle | "LADIES / DO THIS! / aafno outerthigh / target garaunu cha vani" | Voiceover | — |
| Pull-ups (W) | Result first: text "She can do unassisted pull ups…", 2.5 s | Single shot, progress proof | Same as hook | Trending sound | — |
| Postpartum (W) | Problem: "Postpartum exercises for the mums who don't know what to do" | Tutorial, 4 shots, exercise names + sets on screen | Exercise list with reps | Calm music | — |
| She Power dance ×3 (W) | Visual: woman dancing in the gym from second 0 | Single continuous shot, trending song | Little or none | Trending song | "Join our women-only dance fitness classes" + location + phone in caption |
| Womanhood (W) | Visual: flexing abs | 2 shots, 9 s | none | Trending sound | — |
| Female-only POV (L) | Text: "POV: You joined a female-only gym and found your second home" | Montage, 5 shots: members working out, coffee | POV line | Trending song | Location |
| Divine Diva (L) | Text: "Female only gym 🎀" | Montage, 6 shots: reception, members training | "Female only gym 🎀" on every shot | Trending song | — |
| Pageant recap (L) | Group stretching | Vlog montage, 9 shots | "RAGE FITNESS RECAP 🔥…" | Upbeat | — |

### Step 5: Comments: who is watching, and what do they want?

**Actor:** `clockworks/tiktok-comments-scraper` · 139 comments on 5 top videos, 57 s, **$0.174**.

| Video | What the comments say | Meaning |
|---|---|---|
| She Power solo dance videos (6–10× views) | "figure 👌", "gorgeous", "Nora Fatehi", "nice look"; only **1** asks "didi can I join your gym?" | **Reach mostly from men admiring the dancer.** Little sign of women wanting to join |
| **Thigh tutorial** (3.4×) | "My calves look too small, what should I do?", "Is this to increase or reduce?", "Please make a whole-body toning video", "Tell us a hip exercise too", "Lower belly?", "What about chest?", "Are you a trainer?" | **Women asking for help.** The right audience, plus a ready list of content requests |
| Kenyan spin class | Somali-language comments | Off-target; confirms the relevance filter is needed |

**This is the most important finding of the test:** the "winners" by views are not all winners for the client's goal. **Tutorials attract the target audience; solo dance videos attract views.**

### Step 6: Verification: did the AI really see what it says?

Method: downloaded 3 of the videos with yt-dlp, pulled frames every 3 seconds (and every 0.5 s for the first 4 s) with ffmpeg, compared them with the AI's description, and transcribed the audio with faster-whisper. Videos deleted afterwards.

| Video | AI said | What the frames / audio show | Verdict |
|---|---|---|---|
| Thigh tutorial | "LADIES / DO THIS!", 3 exercises (inner, back, outer thigh), green highlights, 6 shots | "DO THIS!" in yellow, green highlight on the thigh, captions "aafno outerthigh", "target garaunu cha vani", band exercise | ✅ **Correct** (its Nepali *transcript* was garbled, but the on-screen text was read correctly) |
| Divine Diva montage | "Female only gym 🎀" on screen, reception desk, women training, 6 shots | Exactly that: text on every shot, reception with neon "SA divine Diva fitness" sign, squats, treadmills | ✅ **Correct** |
| She Power "Aaja ko plan" | Text overlay "Aaja ko plan kya hai?…", dancing, single shot, no speech | Single-shot dancing ✅, but **no text overlay** in any frame: the AI **copied the post caption as on-screen text**. Audio = trending Hindi song she lip-syncs to (AI: "music, trending sound" ✅) | ⚠️ **Partly wrong** |

**AI "why it worked" check:** for all three **losers**, the AI still wrote positive reasons (e.g. pageant recap at 0.1×: "fast-paced montage keeps the viewer engaged"). **This field cannot be used to judge success.**

**Overall AI quality:**

| Field type | Reliability | Use it for |
|---|---|---|
| Descriptive (hook visual, shots, structure, on-screen text, CTA, sound) | ✅ High (2/3 fully right, 1 minor error) | Decoding *what* is in videos |
| Transcript of Nepali speech | ❌ Low | Use on-screen text instead |
| Evaluative ("why it worked") | ❌ Unreliable | Ignore; use winner-vs-loser comparison |

### Step 7: Analysis: what's working for "women + gym" content

Comparing winners and losers (descriptions from step 4, audience from step 5, demand from step 1):

| Pattern | Evidence | Reaches women? |
|---|---|---|
| **1. Short, practical body-part tutorials for women** in Romanized Nepali ("LADIES! DO THIS!", on-screen captions, highlighted muscle) | 3.4×; comments full of women's questions | ✅ **Yes: strongest fit** |
| **2. Life-stage problems** (postpartum, "for mums who don't know what to do") | 7.2× even at 87 s | ✅ Yes |
| **3. Strength / progress proof with a playful text hook** ("not sani anymore 😉") | 9.8× | ✅ Likely (empowering, result-first) |
| **4. Group class energy** (Zumba, dance fitness, spin) | High reach on TikTok + Instagram (Zumba reel 286K); Google: "zumba near me", "zumba classes near me" | ✅ If **group of members**, not a solo dancer |
| **5. Weight loss + food** | Google: "how to lose weight" top; "low calorie foods" breakout | ✅ Demand exists; few local videos (gap) |
| ⚠️ Solo trainer dancing to trending songs | 6–10× views, but comments mostly men | ❌ Mostly the wrong audience |
| ❌ "Female-only gym / safe space" montages, POV ads | 0.4×, 0.7× | Weak |
| ❌ Event recaps (pageant visits) | 0.1× | Weak |

---

## 4. What Nebula Gym should post

| # | Idea | Pattern | Hook (first 2–3 s) | Format | Length | CTA |
|---|---|---|---|---|---|---|
| 1 | "Ladies! Lower belly: do this" | 1 + comment request | Text "LADIES! Tallo pet ko lagi YO GARNUS" + trainer pointing | Tutorial, 3 moves, captions, highlight | 15 s | "Save it. Which body part next? Comment" |
| 2 | "Calves too small? 3 exercises" | 1 + comment request | "Mero calf sano dekhinxa?": answer in 15 s | Tutorial | 15 s | "Save + share with your gym buddy" |
| 3 | "Increase or reduce? Hips explained" | Comment confusion | Trainer to camera: "Yo exercise le hip badaucha ki ghataucha?" | Talking + demo | 20 s | "Ask your question below" |
| 4 | "Postpartum: 4 safe moves for new mums" | 2 | "For mums who don't know where to start" | Tutorial with sets on screen | 30–45 s | "Mums' batch at Nebula Gym, DM us" |
| 5 | "Day 1 vs Day 60: she couldn't do a push-up" | 3 | Result first: member's push-ups now, text "Day 60 😉" | Progress proof | 15 s | "Your Day 1 starts at Nebula Gym" |
| 6 | Zumba / dance class with real members | 4 | Group move on the beat from second 0 | Group class, trending Nepali song | 10–15 s | "Zumba near you: Itahari, 6 am & 5 pm. Call…" |
| 7 | "What to eat for weight loss in Nepal" | 5 (breakout search) | Plate: "Low calorie Nepali khana: 5 options" | Text list over food shots | 20 s | "Save for your grocery list" |
| 8 | "How to lose weight: no crash diet" | 5 | Trainer: "Kasari weight ghataune? 3 rules" | Talking head + text | 20–30 s | "Free consultation for women: DM" |
| 9 | "Whole-body toning in 20 minutes" | Comment request | "20 minute ma pura body tone" | Follow-along | 30 s | "Save + try tomorrow" |
| 10 | "Your questions answered" series | Comments | Screenshot of a real comment as the hook | Reply-to-comment video | 15–20 s | "Ask the next question" |

**Avoid:** solo trainer dance clips aimed at reach, "female-only gym / safe space" montages, event recaps, captions that are only address + phone.

**4-week plan:** 4 videos per week, posted early morning or evening.

| Week | Mix |
|---|---|
| 1 | #1 lower belly, #6 Zumba class, #7 low-calorie food, #10 Q&A |
| 2 | #2 calves, #5 Day 1 vs Day 60 (start), #8 weight loss rules, #6 Zumba |
| 3 | #3 hips, #4 postpartum, #9 whole-body toning, #10 Q&A |
| 4 | Repeat the best 2 formats from weeks 1–3; run this process again on Nebula Gym's own videos |

**How we'll know it works:** comments from women, DMs asking about joining, profile visits, walk-ins mentioning a video. Not views alone.

---

## 5. Pricing

### 5.1 This test (billed by Apify)

| Actor | Units | Unit price | Billed |
|---|---|---|---|
| `clockworks/tiktok-scraper` | 60 videos | $0.0037 | $0.223 |
| `apify/instagram-hashtag-scraper` | 45 reels | $0.0026 | $0.117 |
| `apify/google-trends-scraper` (2 runs) | 4 terms | $0.006 | $0.024 |
| `tubetext/video-breakdown-ai` | 11 videos | $0.03 | $0.330 |
| `clockworks/tiktok-comments-scraper` | 139 comments | $0.00125 | $0.174 |
| **Total** | | | **$0.868** |

### 5.2 Running it monthly for one client

| Setup | Monthly cost | Notes |
|---|---|---|
| As tested | ~$0.87 | Good for most clients |
| Drop Instagram `#ladiesgym`, keep local tags | ~$0.83 | Removes irrelevant results |
| Cheaper comment/Instagram Actors (untested) | ~$0.55 | `apidojo/tiktok-comments-scraper` $0.0003, `scrapesmith/instagram-hashtag-scraper` $0.00045 |
| Own AI instead of `video-breakdown-ai` (est. ~$0.005/video) | ~$0.30–0.45 | Needs development + AI API key |
| Plus human review | ~30 min per client per month | Needed (see section 6) |

**Apify credit used this month:** $2.08 of $5.00 (all tests so far).

---

## 6. Problems found and how to handle them

| # | Problem | Evidence | Fix in the product |
|---|---|---|---|
| 1 | AI "why it worked" praises failures | Positive reasons for all 3 losers | Ignore this field; judge by **winner vs loser comparison** |
| 2 | **Views from the wrong audience** | Solo dance videos: male comments, 1 join question | Analyse comments automatically (who comments, do they ask to join?) and weight results by **target-audience signals** |
| 3 | Foreign videos in local searches | Kenyan spin class (1.9M) ranked top | Filter by language / location words / comment language |
| 4 | Global hashtags | `#ladiesgym` = Doha, India | Use Nepal-specific tags only |
| 5 | Niche search terms have no Google Trends data | "ladies gym", "gym girl" empty | Use broader terms (zumba, weight loss) |
| 6 | AI can mistake caption for on-screen text | She Power video | Minor; spot-check top 3 each month |
| 7 | Nepali speech transcripts garbled | Thigh tutorial transcript | Rely on on-screen text + visuals |
| 8 | Google Trends is slow (2–5 min) | Run times | Run in parallel / monthly |

---

## 7. Verdict

| Question | Answer |
|---|---|
| Can we scrape videos from TikTok / Instagram by topic? | ✅ Yes (Apify): 60 + 45 videos in under a minute each |
| Can AI watch them and describe the content? | ✅ Yes: accurate descriptions of hook, shots, text, sound, CTA ($0.03 per video) |
| Can it tell *why* something worked? | ❌ Not on its own. **Comparing winners vs losers + reading comments** does |
| Can we suggest what the client should create? | ✅ Yes: 10 specific ideas tied to evidence, in about 30 minutes of review |
| Cost? | ✅ $0.87 per client run |
| Ready for clients? | ⚠️ **Yes with human review.** Automate filters (location, audience) before scaling |

**Recommendation:**
1. Adopt this process for client work.
2. Build the automatic relevance and audience filters (problems 2–3) before running it for more than ~5 clients.
3. Pilot with a real client to measure whether the suggested content actually brings female members.

---

## Appendix A: Evidence files (`research-output/nebula-gym/`, not committed)

| File | Step |
|---|---|
| `s1_google_trends.json`, `s1_google_trends_b.json` | Step 1 |
| `s2_tiktok_search.json` | Step 2 (TikTok, 60) |
| `s2_instagram_reels.json` | Step 2 (Instagram, 45) |
| `sel.json` | Step 3 (selected winners / losers) |
| `s3_video_breakdown.json` | Step 4 (11 AI breakdowns) |
| `s4_comments.json` | Step 5 (139 comments) |
| `verify/v0000{1,2,3}_grid.jpg`, `verify/v1_start.jpg` | Step 6 (frames used for verification; videos deleted) |

## Appendix B: Inputs used

```json
// Step 1
{"searchTerms": ["zumba", "weight loss", "gym girl"], "geo": "NP", "timeRange": "today 3-m"}
// Step 2 TikTok
{"searchQueries": ["nepali gym girl", "ladies gym nepal", "women fitness nepal", "female workout nepali"],
 "searchSection": "/video", "resultsPerPage": 15, "shouldDownloadVideos": false}
// Step 2 Instagram
{"hashtags": ["nepaligymgirl", "fitnessnepal", "ladiesgym"], "resultsType": "reels", "resultsLimit": 15}
// Step 4
{"urls": ["<11 selected TikTok URLs>"], "outputLanguage": "English", "includeTranscript": true}
// Step 5
{"postURLs": ["<5 top TikTok URLs>"], "commentsPerPost": 30, "maxRepliesPerComment": 0}
```
