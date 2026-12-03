# Competitor Video Research with Apify: Complete Guide

*Written 2 December 2026. Apify prices and screens change, so re-check them before relying on the numbers.*

This guide documents everything about the competitor video research tool in this project: what it does, how to set it up from scratch, how to run it, what data it collects, what you can do with that data, and what we learned while testing it on gyms in Itahari.

---

## Contents

1. [What this is and why](#1-what-this-is-and-why)
2. [How it works (overview)](#2-how-it-works-overview)
3. [Setup from scratch](#3-setup-from-scratch)
4. [Step A: try it by hand in the Apify website](#4-step-a-try-it-by-hand-in-the-apify-website)
5. [Step B: run it from the Java code](#5-step-b-run-it-from-the-java-code)
6. [What data we can scrape](#6-what-data-we-can-scrape)
7. [What we cannot get](#7-what-we-cannot-get)
8. [How the analysis works](#8-how-the-analysis-works)
9. [Reading the report](#9-reading-the-report)
10. [What you can do with the data](#10-what-you-can-do-with-the-data)
11. [Itahari gym competitors](#11-itahari-gym-competitors)
12. [Test results so far](#12-test-results-so-far)
13. [Costs](#13-costs)
14. [Lessons learned and pitfalls](#14-lessons-learned-and-pitfalls)
15. [Security, legal and ethics](#15-security-legal-and-ethics)
16. [Troubleshooting](#16-troubleshooting)
17. [Code reference](#17-code-reference)
18. [Roadmap](#18-roadmap)

---

## 1. What this is and why

Gyms post videos on TikTok and Instagram. Some get far more views than usual, and those videos show what local audiences respond to. Watching competitors by hand is slow and you can't easily compare numbers.

This tool:

1. **Collects** competitors' public videos and their numbers (views, likes, shares, saves and so on) using **Apify**.
2. **Ranks** videos against each account's own usual performance, so a small gym's surprise hit counts as much as a big gym's.
3. **Saves** a report and a spreadsheet (CSV) you can study.

**The goal:** find out which kinds of videos work for gyms in your area, then make your own versions of those formats. Don't copy the videos themselves.

---

## 2. How it works (overview)

```
 You choose competitor accounts (e.g. 3 Itahari gyms)
                 |
                 v
 Java program  --->  Apify cloud (TikTok Scraper Actor)
                 |        visits the public profiles and collects each video's numbers
                 v
 Raw data saved      research-output/raw_<date>.json   (kept so you can re-analyse for free)
                 |
                 v
 Analysis            outlier score, views per follower, share rate, save rate, patterns
                 |
                 v
 Results             printed report + research-output/video_report_<date>.csv
```

**Apify** is a cloud platform with ready-made scrapers called **Actors**. We use `clockworks/tiktok-scraper`. You pay per result, and the free plan gives **$5 of credit every month**.

---

## 3. Setup from scratch

### 3.1 What you need

| Item | Notes |
|---|---|
| Java 17+ | Already used by this project. Check with `java -version`. |
| This project | Maven wrapper (`mvnw`) included; no separate Maven install needed. |
| Apify account | Free at apify.com. No card needed. |
| Apify API token | See 3.2. |

### 3.2 Get your Apify API token

1. Sign up / log in at **console.apify.com**.
2. Go to **Settings → API & Integrations**.
3. Copy the **Personal API token**.

> ⚠️ **Treat the token like a password.** Anyone with it can spend your credit. Never paste it into chats, code, commits or screenshots. If it leaks, delete it on the same page and create a new one.
>
> **Action needed:** the token used during testing was pasted into a chat. Delete it and create a new one before the next run.

### 3.3 Give the token to the program

The program reads the token from an environment variable called `APIFY_TOKEN`. It is never stored in the code.

**PowerShell (Windows), current window only:**
```powershell
$env:APIFY_TOKEN = "paste_your_new_token_here"
```

**Permanently for your Windows user** (open a new terminal afterwards):
```powershell
[Environment]::SetEnvironmentVariable("APIFY_TOKEN", "paste_your_new_token_here", "User")
```

**Git Bash / Linux / macOS:**
```bash
export APIFY_TOKEN=paste_your_new_token_here
```

### 3.4 Check that the code builds and its tests pass

```powershell
.\mvnw -q test -Dtest=OutlierAnalysisTest
```
No output and no errors means all 8 tests passed. These tests don't call Apify and cost nothing.

---

## 4. Step A: try it by hand in the Apify website

Do this once before using the code, so you know what the data looks like.

1. In Apify Console click **Store**, search **TikTok Scraper**, open the one by **Clockworks** (`clockworks/tiktok-scraper`).
2. Click **Use Actor**.
3. At the top of the input form switch from **Manual** to **JSON** and paste:
   ```json
   {
     "profiles": ["thebyayamshalaofficial", "pinnaclefitnessitahari", "planet.fitness_itahari"],
     "resultsPerPage": 20,
     "profileSorting": "latest",
     "profileScrapeSections": ["videos"],
     "excludePinnedPosts": true,
     "shouldDownloadVideos": false,
     "shouldDownloadCovers": false,
     "shouldDownloadSubtitles": false,
     "shouldDownloadAvatars": false,
     "shouldDownloadMusicCovers": false,
     "shouldDownloadSlideshowImages": false,
     "scrapeRelatedVideos": false
   }
   ```
4. Click **Save & Start**. Wait until the status says **Succeeded** (1–5 minutes).
5. Open the **Output** tab → **Export** → **CSV**.

**How many videos will I get?** `resultsPerPage` counts **per profile and per hashtag**, not in total. 3 profiles × 20 = up to 60 videos. You may get fewer if an account has fewer videos, is private, or the name is wrong.

> ⚠️ Replace example usernames with real ones. In our first test the placeholder names `gymaccount1/2/3` were scraped literally. They turned out to be random real accounts, and that data was useless.

---

## 5. Step B: run it from the Java code

### 5.1 Full run (costs credit)

```powershell
$env:APIFY_TOKEN = "your_token"
.\mvnw -q compile exec:java "-Dexec.args=--profiles=thebyayamshalaofficial,pinnaclefitnessitahari,planet.fitness_itahari --per-account=20"
```
This is the recommended first real run: **60 videos, about $0.22**.

### 5.2 Re-analyse a saved run (free)

Every live run saves the raw Apify data. You can re-run the analysis on it as often as you like without paying:
```powershell
.\mvnw -q compile exec:java "-Dexec.args=--from-file=research-output/raw_2026-12-02_14-02-22.json"
```

### 5.3 All options

| Option | Default | Meaning |
|---|---|---|
| `--profiles=a,b,c` | none | TikTok usernames, without `@`. Comma-separated, no spaces. |
| `--hashtags=x,y` | none | Hashtags to scrape, without `#`. |
| `--per-account=20` | 20 | Videos per profile **and** per hashtag. |
| `--max-charge=0.50` | 0.50 | Most this run may cost, in USD. Apify's minimum is $0.50. |
| `--min-videos=5` | 5 | Videos an account needs before it gets outlier scores. |
| `--top=15` | 15 | How many videos to list in each ranking. |
| `--out=research-output` | research-output | Folder for the raw data and the CSV. |
| `--from-file=path.json` | none | Analyse a saved run instead of calling Apify. |

At least one of `--profiles`, `--hashtags` or `--from-file` is required.

### 5.4 Output files

| File | What it is |
|---|---|
| `research-output/raw_<date>.json` | Everything Apify returned. Keep it for free re-analysis. |
| `research-output/video_report_<date>.csv` | One row per video with all numbers and scores. Opens in Excel or Google Sheets. |

The `research-output/` folder and `dataset_*.csv` exports are in `.gitignore`. They contain other people's account data, so don't commit them.

---

## 6. What data we can scrape

All of it is **public**: what anyone can see on TikTok without logging in.

### 6.1 Per video

| Group | Fields (CSV column / Apify field) |
|---|---|
| Performance | views (`playCount`), likes (`diggCount`), comments (`commentCount`), shares (`shareCount`), saves (`collectCount`) |
| Content | caption (`text`), hashtags, mentions, music / sound used, length in seconds, photo slideshow or video |
| Timing | exact date and time posted (`createTimeISO`) |
| Flags | pinned (`isPinned`), paid boost / ad (`isAd`), brand partnership (`isSponsored`), shop product attached |
| Link | URL to watch the video (`webVideoUrl`) |
| Optional, extra cost | video file, subtitles / transcript, cover image |

### 6.2 Per account

Followers (`fans`), following, total likes (`heart`), number of videos, bio, bio link, verified badge.

### 6.3 With other Apify scrapers (not built into our code yet)

| Scraper | Gives you |
|---|---|
| TikTok Comments Scraper | Comments on chosen videos: what people ask, praise or complain about |
| TikTok Hashtag / Search Scraper | Everyone posting on a topic, not only known gyms |
| TikTok Trends / Sound scrapers | Rising sounds and hashtags |
| Instagram Reel Scraper (`apify/instagram-reel-scraper`) | Almost the same data for Instagram Reels, plus transcripts |
| Facebook scrapers | Possible, but none are set up; several Itahari gyms are Facebook-only |

---

## 7. What we cannot get

- Anything from **private** accounts.
- **Who** watched (age, gender, city).
- **Reach, profile visits, link clicks, DMs**, which only the account owner sees.
- How much a competitor **spent on ads**.
- **Membership numbers or prices**, unless someone posts them publicly.
- **Business results** (sign-ups). Views are not members.

---

## 8. How the analysis works

### 8.1 Outlier score (the main metric)

```
outlier score = video views ÷ median views of that account's videos
```
- **3× or more = an outlier**: this video clearly beat the account's normal, so study it.
- It's fair to small accounts. A gym with 800 followers whose video gets 10× its usual views is a stronger signal than a big account's ordinary 1M-view video.
- An account needs **at least 5 videos** (`--min-videos`) to get scores. One video says nothing about what's normal for that account.
- The **median** (middle value) is used instead of the average, so one viral video doesn't distort the baseline.

### 8.2 What counts toward an account's "normal"

| Video type | In the baseline? | Why |
|---|---|---|
| Normal (organic) | Yes | This is what "normal" means |
| Pinned | No | Usually old hits kept at the top |
| Paid ad (`isAd`) | No, if 5+ organic videos remain | Boosted with money |
| Brand partnership (`isSponsored`) | No, if 5+ organic videos remain | Often promoted |
| Account boosts almost everything | Falls back to all non-pinned videos | Otherwise the account gets no score at all (we hit this with Gymshark: 9 of 10 posts were ads) |

Ads are still listed in the results, marked `[ad]`.

### 8.3 Other metrics

| Metric | Formula | Tells you |
|---|---|---|
| Views per follower | views ÷ followers | Reach beyond the account's own audience. Works even with 1 video per account (hashtag results). |
| Share rate | shares ÷ views | Relatable / funny: people send it to friends, which spreads the gym's name. |
| Save rate | saves ÷ views | Useful: people keep it (workouts, tips). |

### 8.4 Pattern summary

When there are outliers, the report compares them with normal videos on:
- median **length**,
- median **share rate** and **save rate**,
- the **hashtags** that appear most in outliers.

---

## 9. Reading the report

Example from a real test run:

```
=== ACCOUNTS ===
gymshark                      10 videos    6,700,000 followers  median views       37,000

=== TOP VIDEOS vs THEIR ACCOUNT'S MEDIAN (>= 3.0x = study it) ===
 27.0x  gymshark                 1,000,000 views  share 0.56%  save 1.88%   35s  [ad] lots of littles. @sam_sulek ...
         https://www.tiktok.com/@gymshark/video/7710350846382345494
```

| Part | Meaning |
|---|---|
| `27.0x` | This video got 27 times the account's usual views |
| `1,000,000 views` | Raw views |
| `share 0.56%  save 1.88%` | Engagement quality |
| `35s` | Length |
| `[ad]` | It was paid-boosted, so part of the reach was bought |
| URL | Open it and **watch it**: the numbers say *what* worked, watching tells you *why* |

**Sections of the report:**
1. **ACCOUNTS**: each account's video count, followers and usual (median) views.
2. **TOP VIDEOS vs THEIR ACCOUNT'S MEDIAN**: the outlier ranking. Start here.
3. **TOP VIDEOS BY VIEWS PER FOLLOWER**: useful for hashtag results.
4. **PATTERNS**: how outliers differ from normal videos.

---

## 10. What you can do with the data

### 10.1 Find the videos that worked
Sort by outlier score. Watch every video at 3× or more and write down:
- the **hook** in the first 2–3 seconds (question, bold claim, transformation, on-screen text),
- the **format** (see 10.2),
- who is on screen (trainer, member, owner, nobody),
- the **call to action** ("DM us", "comment X", "visit at BP Chowk").

### 10.2 Find the winning formats
Tag each video with one format and compare average outlier scores:

| Format | Example |
|---|---|
| Transformation | Member before / after |
| Trainer tip | "3 mistakes on bench press" |
| Group class | Zumba, cardio Friday |
| Member shoutout / story | A regular member's journey |
| Gym tour / equipment | New machines arrived |
| Offer / price | "Dashain offer: 3 months for Rs. X" |
| Festival greeting | Dashain / Tihar wishes |
| Motivation edit | Quote + music + workout clips |
| Humour / skit | Gym etiquette jokes, trends |
| Event | Anniversary party, competition |

Result: "In Itahari, X and Y win; festival greetings flop" (for example).

### 10.3 Pick the best length and time
Compare outliers vs normal videos by **length** and by **posting hour / weekday**. Example finding: "15–30 s videos posted 6–8 pm do 2× better."

### 10.4 Pick hashtags and sounds
List the hashtags and sounds that keep appearing in outliers. Check for local tags (`#itahari`, `#sunsari`, `#nepalgym`) vs global tags.

### 10.5 Judge engagement quality
- High **save rate** → teaching content works → make more tips / workouts.
- High **share rate** → relatable content works → make more humour / member stories.
- High views but low saves and shares → probably reach without real interest (often ads).

### 10.6 Track competitors over time
Run monthly (or weekly) with the same accounts and compare:
- Who is growing followers and median views?
- Who is posting more often?
- Who started running ads (`[ad]` flags)?
- New offers, new classes, new trainers?

### 10.7 Find content gaps (needs the Comments Scraper)
Scrape comments on the top videos and list repeated questions: price, timings, ladies' batch, parking, personal training cost. If no gym has a video answering a common question, that's an easy win.

### 10.8 AI video analysis (later)
Download only the top ~10 outlier videos (or just their transcripts) and ask an AI model for structured notes: hook, scene count, text overlays, music type, CTA, "why it might work". This turns observation into a repeatable brief.

### 10.9 Turn it into a content plan
Combine everything into a monthly plan, for example:

| # | Format | Hook | Length | CTA |
|---|---|---|---|---|
| 1 | Transformation | "6 months ago she couldn't do one push-up" | 20 s | "DM for a free trial week" |
| 2 | Trainer tip | "Stop doing squats like this" | 15 s | "Save this for leg day" |
| … | … | … | … | … |

**Adapt the pattern; never copy or re-upload a competitor's video.**

### 10.10 Measure your own results
Views are not members. For each of your own videos, log DMs, calls and walk-ins mentioning it during the following week. Over time this shows which formats actually bring customers, which competitor data can't tell you.

---

## 11. Itahari gym competitors

Found by web search on 2 December 2026. TikTok usernames were confirmed with a small Apify run. Instagram usernames are **not yet confirmed**.

### 11.1 TikTok (confirmed)

| Gym | Username | Followers | Location | Latest video (sample) |
|---|---|---|---|---|
| The Byayamshala | `thebyayamshalaofficial` | 286,300 | BP Chowk, Itahari | 4,492 views, 19 s, motivation |
| Pinnacle Fitness | `pinnaclefitnessitahari` | 817 | Sangeet Chowk, Itahari-6 | 1,146 views, 33 s, Zumba class |
| Planet Fitness | `planet.fitness_itahari` | 203 | Itahari | 776 views, Dashain greeting slideshow |

### 11.2 Instagram (not confirmed)

| Gym | Username | Notes |
|---|---|---|
| Planet Fitness & Spa | `planet_fitness_itahari` | about 360 followers, 151 posts |
| The Byayamshala | `thebyayamshalafitness` | listed on its Facebook page |
| HT Gym and Fitness Place | `htgym_` | about 55 followers |
| Pinnacle Fitness | `pinnacle___fitness` | linked from its TikTok bio |

### 11.3 Facebook only (not covered by our scrapers yet)

Workout Station (Halgada), Oasis Fitness Center, Iron Fitness Gym.

### 11.4 Full scrape results (2 December 2026)

**Run:** 3 gyms × 20 latest videos = 60 videos, about $0.22. Raw data: `research-output/raw_2026-12-02_14-38-37.json`, CSV: `research-output/video_report_2026-12-02_14-38-37.csv`. No video was a paid ad, pinned, or sponsored, so all 60 are organic.

> **Sample-size warning:** 20 videos per gym, 60 in total. Treat every finding below as a strong hint to test, not a proven rule. Times are Nepal time (UTC+5:45).

#### Account overview

| | The Byayamshala | Pinnacle Fitness | Planet Fitness |
|---|---|---|---|
| Followers | 286,300 | 817 | 203 |
| Total videos ever | 4,945 | 201 | 45 |
| Videos scraped cover | 24 Nov – 2 Dec (9 days) | 2 Aug – 1 Dec (4 months) | 14 Jul – 21 Oct (3 months) |
| Posting rate | **~20 per week** (2–3 a day) | ~1 per week | ~1.4 per week, daily in July, **silent since 21 Oct** |
| Median views | 4,291 | 1,820 | 3,222 |
| Views ÷ followers | 0.015 (1.5%) | 2.2× | **15.9×** |
| Median length | 22 s | 27 s | 32 s |
| Like rate | **7.4%** | 3.9% | 2.9% |
| Share rate | 0.08% | 0.12% | **0.18%** |
| Save rate | **0.15%** | 0.07% | 0.05% |
| Captions | Mostly address + phone, or blank hashtags | Mostly address + phone | **Written jokes / relatable stories** |
| Trend (first 10 vs last 10 videos) | 4,820 → 4,170 (flat) | 2,182 → 1,094 (**halved**) | 2,454 → 3,660 (rising, then stopped posting) |

#### The outliers (3× or more of the gym's own median)

| Score | Gym | Views | Video | What it is |
|---|---|---|---|---|
| **4.4×** | Byayamshala | 18,700 | [link](https://www.tiktok.com/@thebyayamshalaofficial/video/7714144649715256596) | "Fun time after leg day 😂": humour, posted 07:26 |
| **4.3×** | Byayamshala | 18,300 | [link](https://www.tiktok.com/@thebyayamshalaofficial/video/7712658835340725556) | Workout clip, address caption, posted 07:20, trending (non-original) sound, 36 saves |
| **3.9×** | Planet Fitness | 12,700 | [link](https://www.tiktok.com/@planet.fitness_itahari/video/7674801677844647186) | "That one group of boys who can't do ANYTHING alone 😭": relatable humour, **86 shares** (most in the dataset), posted 06:55 |
| **3.6×** | Byayamshala | 15,500 | [link](https://www.tiktok.com/@thebyayamshalaofficial/video/7713781357700287764) | Workout clip, hashtags only, posted 07:56, 31 saves |

Close behind (2–3×): Byayamshala blank-caption clip 11,500 (2.7×), **Pinnacle Dashain 50% OFF offer** 4,784 (2.6×, **59 shares**), **Pinnacle Zumba class** 4,501 (2.5×), **Planet "dinosaurs started lifting" member interview** 7,954 (2.5×), Byayamshala **Friday cardio** 8,885 (2.1×).

> **Watch these videos.** The numbers say *what* worked. Only watching tells you *why*: the first 2 seconds, who is on screen, the music, the text on screen. Several Byayamshala winners have no descriptive caption, so the reason is in the video itself.

#### Pattern 1: humour and relatable situations win

Median outlier score by format (all 3 gyms; tagged from the captions):

| Format | Median score | Videos |
|---|---|---|
| Offer / promo with a clear deal | 1.56× | 3 |
| Group class (Zumba, cardio, yoga) | 1.54× | 5 |
| **Humour / relatable gym situation** | **1.47×** | 13 |
| Plain workout clip + address/phone caption | 0.93× | 25 |
| Festival / notice | 0.81× | 4 |
| **Motivation quote** ("If it doesn't challenge you…") | **0.73×** | 10 |

- **Planet Fitness**, with only 203 followers, gets **16 views per follower**. Its humour skits ("5 PM gym = waiting line with dumbbells", "first time on the abs machine", "trainer shows correct form, member ignores him") reach far beyond its followers. TikTok pushes them to non-followers because people watch and share them.
- **Motivation quotes are the weakest format** at all three gyms, even though gyms post them a lot.
- **Address-and-phone captions** on plain workout clips perform at about average. They don't hurt, but they're not the reason a video wins.

#### Pattern 2: post early in the morning

| Posted (Nepal time) | Median score | Videos |
|---|---|---|
| **05:00–09:00** | **1.31×** | 21 |
| 09:00–13:00 | 0.93× | 21 |
| 13:00–17:00 | 0.88× | 7 |
| 17:00–24:00 | 0.84× | 11 |

- **Byayamshala:** morning posts median **1.5×** vs 0.86× later. All 4 of its top videos were posted 07:20–07:56 or around noon; afternoon posts (15:40–17:08) never beat 0.9×.
- **Planet Fitness:** morning posts 1.08× vs 0.77× later; its best video went up at 06:55.
- **Pinnacle** posts mostly 10:00–13:00 and has never tested early mornings properly (4 videos).
- Likely reason: gym-goers scroll TikTok around their morning workout.

#### Pattern 3: offers and classes get shared

- Pinnacle's **Dashain 50% OFF video** got 59 shares (1.23%), its highest. People forward deals to friends.
- **Group classes** (Zumba, Friday cardio, yoga day) beat plain workout clips at both gyms that post them.
- But offers as a **static slideshow** flop: Planet's Dashain offer slideshow got 0.3×. Same message, wrong format. **Make offers as videos, not image posts.**

#### Pattern 4: slideshows and greetings flop

All 3 of Planet's photo slideshows (flood-closure notice, Dashain offer, Dashain greeting) scored **0.2–0.4×**, the 3 worst videos in the whole dataset. Festival content works only as **real video of an event**: Planet's Lakhey dance at the gym got 1.5×, its Bishwakarma Puja video 1.2×.

#### Pattern 5: volume alone doesn't win

- **Byayamshala** posts ~20 times a week and has a huge following, yet each video reaches only ~1.5% of followers. Its strength is **like rate (7.4%)** and **saves**: the audience likes the workout content, but it rarely shares it (0.08%), so it doesn't spread.
- **Pinnacle**'s views have **halved** over four months with the same formula (address caption + workout clip). The audience has seen it.
- **Planet** found a winning formula (humour, rising from 2.4K to 3.7K median) and then **stopped posting on 21 Oct**. This is a gap: its audience is unserved.

### 11.5 What this means: the opportunity

1. **Nobody in Itahari owns "funny + local".** Planet proved it works (16 views per follower), then went quiet. Byayamshala has only 2 humour videos and both beat its median.
2. **Nobody makes useful content.** Save rates are very low everywhere (0.05–0.15%). No gym posts tips, form corrections, beginner guides or diet basics, which are the videos people save and come back to. That's an open lane.
3. **Mornings are under-used** by Pinnacle; afternoons are over-used by Byayamshala.
4. **Offers work as videos.** Dashain/Tihar/New Year offers should be filmed, not designed as image slides.
5. **Comments are almost zero everywhere** (0.06–0.15%). Captions rarely ask a question. A simple "comment X" or "tag your gym buddy" is an easy edge.

### 11.6 Suggested content plan (test for one month)

Adapt these patterns; don't copy any specific video.

| # | Format | Example idea | Length | Post | CTA |
|---|---|---|---|---|---|
| 1 | Relatable humour | "Types of people at an Itahari gym at 6 am" | 15–30 s | 06:30–08:00 | "Tag the one who's always late 😂" |
| 2 | Relatable humour | "Trainer explaining form vs what the member actually does" (your own version) | 15–25 s | 06:30–08:00 | "Comment 🙋 if this is you" |
| 3 | Group class | Zumba / cardio class with real members, energetic music | 20–30 s | 06:30–08:00 | "Morning batch at 6 am, call 98…" |
| 4 | Useful tip (open lane) | "3 mistakes beginners make on the chest press" | 20–40 s | 06:30–08:00 | "Save this for your next chest day" |
| 5 | Useful tip | "What to eat before a morning workout (Nepali food)" | 20–40 s | 06:30–08:00 | "Save + share with your gym buddy" |
| 6 | Member story | Real member's 3-month change, in Nepali | 30–45 s | 06:30–08:00 | "DM for a free trial day" |
| 7 | Offer (video) | Trainer announcing the festival offer on the gym floor | 15–25 s | 06:30–08:00, 3–5 days before the festival | "Offer ends on X, share with a friend" |
| 8 | Festival event | Real celebration at the gym (puja, dance, members) | 20–40 s | Same day | "Happy X from our gym family" |

**Avoid or reduce:** image slideshows, stand-alone motivation quotes, posting in the afternoon, captions that are only address and phone number.

**Rhythm:** start with 4–5 videos a week, all posted 06:30–08:00. After 4 weeks, run this tool on your own account to see which formats beat your median.

### 11.7 Next research steps

- Scrape **comments** on the top 10 videos to see what people ask (price, timings, ladies' batch).
- Add **Instagram** for the same gyms; Pinnacle's Instagram is `pinnacle___fitness` (from its TikTok bio).
- Re-run monthly to see whether Planet comes back and whether Pinnacle's decline continues.
- Watch the 4 outliers and note the hook, music and on-screen text.

### 11.8 Sources

- [The Byayamshala on TikTok](https://www.tiktok.com/@thebyayamshalaofficial)
- [Pinnacle Fitness Itahari (TikTok)](https://www.tiktok.com/discover/pinnacle-fitness-itahari)
- [The Byayamshala on Facebook](https://www.facebook.com/thebyayamshala/)
- [Planet Fitness Itahari on Facebook](https://www.facebook.com/planetfitnessitahari/)
- [Planet Fitness & Spa on Instagram](https://www.instagram.com/planet_fitness_itahari/)
- [HT Gym and Fitness Place on Instagram](https://www.instagram.com/htgym_/)
- [Pinnacle Fitness on Facebook](https://www.facebook.com/p/Pinnacle-Fitness-61568925270515/)
- [Workout Station on Facebook](https://www.facebook.com/p/workout-station-100087505254854/)
- [Oasis Fitness Center on Facebook](https://www.facebook.com/osisclub123/)

---

## 12. Test results so far

### 12.1 Unit tests (offline, free): 8 of 8 pass

| Test | Checks |
|---|---|
| `outlierScoreIsViewsOverAccountMedian` | 5,000 views vs usual 1,000 = 5.0×; rates calculated correctly |
| `accountsWithTooFewVideosGetNoOutlierScore` | 1 video → no outlier score, views per follower still works |
| `pinnedVideosAreLeftOutOfTheMedian` | Old pinned hits don't raise the baseline |
| `adsAreLeftOutOfTheMedianWhenEnoughOrganicVideosRemain` | Paid boosts excluded when possible |
| `accountThatBoostsMostPostsFallsBackToAllVideos` | Gymshark-style accounts still get scores |
| `parsesVideoItemsAndSkipsErrorAndEmptyProfileItems` | Real-shaped Apify items parsed; private / empty profiles skipped |
| `inputTurnsOffPaidDownloads` | Video downloads are off by default |
| `csvEscapesQuotesNewlinesAndFormulas` | Captions can't break the CSV or run as spreadsheet formulas |

### 12.2 Live runs (about $0.08 in total)

| # | Input | Result |
|---|---|---|
| 1 | Website run with placeholder names + `#gymmotivation` | 32 rows; 12 useless (placeholder accounts), 20 usable hashtag videos |
| 2 | Code: `gymshark` + `#gymmotivation`, $0.10 cap | ❌ Rejected: Apify's minimum cap is $0.50 (code fixed) |
| 3 | Same, $0.50 cap | ✅ 20 videos. Found the "ads" bug (Gymshark got no scores) |
| 4 | Re-analysis of run 3 after the fix (free) | ✅ Gymshark video scored 27× its usual views |
| 5 | 3 Itahari gyms, 1 video each | ✅ All usernames valid |
| 6 | **3 Itahari gyms × 20 videos** | ✅ 60 videos, ~$0.22, all organic (no ads / pins). Findings in section 11.4 |

**Total spent so far: about $0.30 of the $5 monthly credit.**

### 12.3 What the `#gymmotivation` hashtag showed

From 20 top hashtag videos (one per account), ranked by views per follower:
- Almost all were **motivation edits** (quote + gym footage + music), not gyms showing their own place.
- Top performers were **short: 12–34 seconds**.
- **Saves (1.4–2.9%) beat shares (0.3–0.9%)**: people keep these to rewatch.
- A 2,500-follower account got 905K views: small accounts can break out in this niche.

### 12.4 Not tested yet

- Instagram (not built yet).
- Opening the CSV in Excel / Sheets (should work: UTF-8 with BOM).

---

## 13. Costs

| Item | Cost |
|---|---|
| Free plan credit | $5.00 / month, resets monthly, unused credit doesn't carry over |
| TikTok Scraper | from **$3.70 per 1,000 videos** (shown on its page; the free plan may pay a little more; check its **Pricing** tab) |
| Video / subtitle / image downloads | extra, which is why they're off by default |
| When credit runs out | Runs stop; you are **not** charged more on the free plan |

| Run size | Videos | Cost (approx.) | Runs per month on free credit |
|---|---|---|---|
| 3 Itahari gyms × 20 | 60 | $0.22 | ~22 |
| 5 accounts × 20 | 100 | $0.37 | ~13 |
| 10 accounts × 30 | 300 | $1.11 | ~4 |

Check actual spend after each run in **Apify Console → Billing → Usage**.

---

## 14. Lessons learned and pitfalls

1. **Placeholder names get scraped for real.** Always replace example usernames.
2. **`resultsPerPage` is per profile / per hashtag**, not a total.
3. **Apify's minimum cost cap is $0.50.** Lower values are rejected; the code now enforces this.
4. **Many accounts boost most posts.** 9 of Gymshark's last 10 TikToks were ads. The baseline rule (8.2) handles this.
5. **Hashtag results give one video per account**, so no outlier score; use views per follower for them.
6. **Pinned videos** are excluded by default (`excludePinnedPosts`) because they skew the ranking.
7. **Small local market = small sample.** Treat early findings as hypotheses and test them by posting.
8. **Numbers are a snapshot** at scrape time and can differ slightly from what you see when logged in.
9. **Windows console** may show emojis / Nepali text as `?`. The CSV keeps them correctly.

---

## 15. Security, legal and ethics

- **Token:** environment variable only; never in code, chat or git. Rotate if leaked.
- **Public data only.** Apify scrapes logged-out, public pages. Never scrape using your own logged-in account.
- **Personal data:** results include names, usernames and bios. Keep files private, don't commit them (they are git-ignored), and delete what you no longer need.
- **Platform terms:** TikTok's terms generally restrict automated collection. Courts in some places have allowed scraping of public data, but this is not settled everywhere. This is not legal advice. Keep usage small and for research.
- **Copyright:** study patterns. **Never download and re-upload a competitor's video** or copy it shot for shot.

---

## 16. Troubleshooting

| Message / symptom | Cause | Fix |
|---|---|---|
| `Set the APIFY_TOKEN environment variable` | Token not set in this terminal | `$env:APIFY_TOKEN = "..."` |
| `HTTP 401 (token wrong or revoked)` | Wrong / deleted token | Copy a fresh token from Settings |
| `HTTP 402 (out of Apify credit)` | $5 used up | Wait for next month or upgrade |
| `HTTP 408 (run took over 300 s)` | Too many videos for a synchronous run | Use fewer profiles or lower `--per-account` |
| `HTTP 400 ... max-total-charge-usd-below-minimum` | Cap below $0.50 | Use `--max-charge=0.50` or more |
| `skipped x: PROFILE_PRIVATE` | Private account | Remove it |
| `skipped x: NOT_FOUND` | Misspelled username | Check the name after `@` in the profile URL |
| `skipped x: Profile has no videos` | Empty account or login wall | Remove it or try later |
| `(too few videos for outlier score)` | Fewer than 5 usable videos | Increase `--per-account` or use views per follower |
| `Unknown argument` | Option without `--name=value` form | e.g. `--per-account=20` |

---

## 17. Code reference

All in package `com.udaan.research`, separate from the image pipeline.

| File | Role |
|---|---|
| `src/main/java/com/udaan/research/ApifyClient.java` | Calls Apify's REST API (`run-sync-get-dataset-items`). Token via `Authorization: Bearer` header, never in the URL. Caps results (`maxItems`) and cost (`maxTotalChargeUsd`). Clear error hints for 401 / 402 / 408. |
| `src/main/java/com/udaan/research/TikTokVideo.java` | One video record; parses Apify JSON; skips error / empty-profile items with a reason. |
| `src/main/java/com/udaan/research/OutlierAnalysis.java` | Outlier score, views per follower, share / save rate, baseline rules, outlier hashtags. |
| `src/main/java/com/udaan/research/CompetitorVideoResearch.java` | Command-line program: options, Apify input, raw-data save, report, CSV. |
| `src/test/java/com/udaan/research/OutlierAnalysisTest.java` | 8 offline unit tests. |
| `pom.xml` | Adds `jackson-databind` (JSON) and `exec-maven-plugin` (run with `mvnw exec:java`). |
| `.gitignore` | Ignores `research-output/` and `dataset_*.csv`. |

**Apify input sent by the code** (for each run):
```json
{
  "profiles": ["..."], "hashtags": ["..."],
  "resultsPerPage": 20, "profileSorting": "latest", "profileScrapeSections": ["videos"],
  "excludePinnedPosts": true, "scrapeRelatedVideos": false,
  "shouldDownloadVideos": false, "shouldDownloadCovers": false, "shouldDownloadSubtitles": false,
  "shouldDownloadAvatars": false, "shouldDownloadMusicCovers": false, "shouldDownloadSlideshowImages": false
}
```

**CSV columns:** `account, followers, views, likes, comments, shares, saves, duration_s, posted, outlier_score, views_per_follower, share_rate, save_rate, pinned, sponsored, ad, slideshow, hashtags, url, caption`

---

## 18. Roadmap

| Phase | What | Status |
|---|---|---|
| 0 | Manual run in Apify website | ✅ Done |
| 1 | Java scraper + outlier report + CSV | ✅ Done, tested |
| 1a | Full scrape of the 3 Itahari gyms (60 videos, ~$0.22) | ✅ Done, see 11.4–11.6 |
| 1b | Add Instagram Reel Scraper; confirm Instagram usernames (`pinnacle___fitness` found in Pinnacle's TikTok bio) | ⏭ Next |
| 1c | Add a few larger Nepali fitness accounts for comparison | To do |
| 2 | Comments scraping on top videos (content gaps) | To do |
| 2b | Format tagging + posting time analysis in the report | To do |
| 3 | AI analysis of top outlier videos / transcripts | To do |
| 4 | Monthly content-plan generator | To do |
| 5 | Scheduled monthly runs + trend history | To do |

**Open decisions:**
1. Instagram too, or TikTok only?
2. Itahari only, or add Nepal-wide accounts?
3. Internal use for one gym, or a service for several gym owners?
4. Monthly budget ceiling for scraping and AI.
