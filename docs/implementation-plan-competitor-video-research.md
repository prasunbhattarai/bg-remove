# Implementation Plan: Competitor Video Research Using Apify


---

## 1. Purpose

This document describes how we will build a tool that collects competitors' public short-form videos (TikTok, later Instagram), measures which ones perform unusually well, and turns those findings into a content plan for a gym. It covers the objectives, scope, design, technology, phases, cost, risks and the decisions needed from the supervisor.

## 2. Background and problem

Gyms compete for attention on TikTok and Instagram. Some of their videos get many times more views than usual, and those videos show what local audiences respond to. Today this is judged by scrolling manually, which is:

- **slow**: each competitor's videos must be opened one by one;
- **unmeasured**: there is no fair way to compare a small gym's hit with a large gym's ordinary video;
- **not repeatable**: nothing is recorded, so changes over time are invisible.

**Apify** (apify.com) is a cloud platform with ready-made scrapers ("Actors") that collect public social-media data on demand and return it in a structured format. Using it removes the need to build and maintain our own scrapers.

## 3. Objectives

1. Automatically collect the latest public videos and their engagement numbers for chosen competitor accounts.
2. Rank each video against **its own account's normal performance** (outlier score), so small and large accounts can be compared fairly.
3. Identify patterns among the winning videos: format, length, posting time, hashtags, engagement type.
4. Produce a report and spreadsheet that a non-technical person can act on.
5. Keep the running cost within Apify's free monthly credit ($5) during the trial.

## 4. Scope

### 4.1 In scope

| Item | Phase |
|---|---|
| TikTok video collection for chosen accounts and hashtags | 1 (done) |
| Outlier scoring, engagement rates, pattern summary, CSV report | 1 (done) |
| Field test on Itahari gyms | 1 (done) |
| Instagram Reels collection | 2 |
| Comment collection on top videos (customer questions) | 2 |
| Format tagging and posting-time analysis in the report | 2 |
| AI analysis of top videos (hook, structure, call to action) | 3 |
| Monthly content-plan generation | 4 |
| Scheduled monthly runs and history tracking | 5 |

### 4.2 Out of scope

- Private accounts or any data behind a login.
- Audience demographics, reach, DMs, ad spend (not publicly available).
- Facebook (several Itahari gyms are Facebook-only; can be added later with a separate scraper).
- Downloading and reposting competitors' videos.
- A web interface (command-line tool and spreadsheet output only, for now).

## 5. Approach and design

### 5.1 Workflow

```
1. Choose competitor accounts (e.g. 3 Itahari gyms)
2. Java program sends a request to Apify (TikTok Scraper Actor)
3. Apify visits the public profiles and returns each video's data
4. Raw data is saved (research-output/raw_<date>.json) for free re-analysis
5. Analysis: outlier score, views per follower, share and save rates, patterns
6. Output: printed report + spreadsheet (research-output/video_report_<date>.csv)
7. A person watches the top videos and turns patterns into a content plan
```

### 5.2 Components

All code is in package `com.udaan.research`, kept separate from the existing image-processing code in the same repository.

| Component | Responsibility |
|---|---|
| `ApifyClient` | Calls the Apify REST API. Reads the API token from an environment variable. Caps both the number of results and the cost per run. Gives clear error messages (wrong token, out of credit, timeout). |
| `TikTokVideo` | Represents one video. Reads Apify's data and skips error items (private, missing or empty profiles). |
| `OutlierAnalysis` | Calculates the outlier score and engagement rates; decides which videos count toward an account's "normal". |
| `CompetitorVideoResearch` | The command-line program: options, Apify request, saving raw data, printing the report, writing the CSV. |
| `OutlierAnalysisTest` | Automated unit tests (no network, no cost). |

### 5.3 Data collected (per video)

| Group | Fields |
|---|---|
| Performance | views, likes, comments, shares, saves |
| Content | caption, hashtags, music/sound, length, video or photo slideshow |
| Timing | date and time posted |
| Flags | pinned, paid ad, brand-sponsored |
| Account | followers, total videos, total likes, bio |
| Link | URL of the video |

### 5.4 Analysis method

| Metric | Formula | Purpose |
|---|---|---|
| **Outlier score** | video views ÷ median views of that account | Main ranking. **3× or more = outlier**, worth studying. Requires at least 5 videos from the account. |
| Views per follower | views ÷ followers | Reach beyond the account's own followers; works for hashtag results with one video per account. |
| Share rate | shares ÷ views | Relatable content that spreads the gym's name. |
| Save rate | saves ÷ views | Useful content people keep (tips, workouts). |

**Baseline rules:** the account's "normal" (median) excludes pinned videos (often old hits) and paid or sponsored posts (boosted with money). If an account boosts almost every post, leaving fewer than 5 normal videos, all non-pinned videos are used instead, and boosted videos are marked `[ad]` in the report. The median is used instead of the average so that one viral video does not distort the baseline.

## 6. Technology

| Item | Choice | Reason |
|---|---|---|
| Language | Java 17 | Same as the existing project |
| Build | Maven (wrapper included) | Same as the existing project |
| HTTP | Java built-in `HttpClient` | Apify has no official Java client; no extra library needed |
| JSON | Jackson (`jackson-databind`) | Standard, reliable JSON library |
| Data source | Apify Actor `clockworks/tiktok-scraper` | Maintained by Apify, about 414K users, rated 4.8 |
| Tests | JUnit 5 | Already used by the project |
| Output | CSV (UTF-8) | Opens in Excel and Google Sheets |

## 7. Implementation phases and timeline

Durations assume part-time work and start after supervisor approval.

| Phase | Work | Output | Duration | Status |
|---|---|---|---|---|
| **0** | Manual test in the Apify website; check data quality | Sample CSV | 1 day | ✅ Done |
| **1** | Java scraper, outlier analysis, report, CSV, unit tests; field test on 3 Itahari gyms | Working tool, test report, findings | 1 week | ✅ Done |
| **2** | Add Instagram Reels; scrape comments on top videos; add format and posting-time analysis to the report | Combined TikTok + Instagram report; list of customer questions | 1–2 weeks | ⏭ Awaiting approval |
| **3** | Send the top ~10 videos (or their transcripts) to an AI model to extract hook, structure, on-screen text and call to action | Structured notes per top video | 1–2 weeks | Planned |
| **4** | Generate a monthly content plan from the findings | Monthly content plan (8–12 video ideas) | 1 week | Planned |
| **5** | Schedule monthly runs; keep history to show trends per competitor | Monthly trend report | 1 week | Planned |

## 8. Deliverables

| # | Deliverable | Status |
|---|---|---|
| D1 | Source code (`com.udaan.research`) with unit tests | ✅ Delivered |
| D2 | User guide: setup, running, interpreting results (`docs/competitor-video-research-guide.md`) | ✅ Delivered |
| D3 | Test run report (`docs/test-run-report-competitor-video-research.md`) | ✅ Delivered |
| D4 | First competitor findings and content plan for Itahari | ✅ Delivered (in D3 and D2) |
| D5 | Instagram + comments support | Phase 2 |
| D6 | AI video analysis | Phase 3 |
| D7 | Monthly content plan and trend reports | Phases 4–5 |

## 9. Cost and budget

| Item | Cost |
|---|---|
| Apify free plan | $5 credit per month, renews monthly, no card needed |
| TikTok Scraper | from $3.70 per 1,000 videos |
| Video / subtitle downloads | Extra; switched off by default |
| Spent so far (Phases 0–1, all testing) | **About $0.30** |

| Monthly scenario | Videos | Approx. cost |
|---|---|---|
| 3 Itahari gyms × 20 videos, TikTok only | 60 | $0.22 |
| 3 gyms × 20, TikTok + Instagram | 120 | about $0.50 |
| 10 accounts × 30, both platforms + comments | ~700 | about $3 |

All scenarios fit within the free $5 monthly credit. AI analysis (Phase 3) on about 10 short videos is expected to cost well under $1 per month. When the free credit runs out, runs stop. Nothing extra is charged on the free plan.

**Cost controls built in:** a maximum number of results per run, a maximum cost per run ($0.50 default, Apify's minimum), and paid downloads switched off.

## 10. Risks and mitigations

| Risk | Impact | Likelihood | Mitigation |
|---|---|---|---|
| Small local market: only 3 active gyms on TikTok | Findings rest on a small sample | High | Treat findings as hypotheses; test by posting; add larger Nepali fitness accounts for comparison |
| Scraper breaks when TikTok changes | Runs fail temporarily | Medium | Apify maintains the Actor; raw data is saved; errors are reported clearly |
| Views don't equal new members | Wrong success measure | Medium | Track DMs, calls and walk-ins after each video |
| API token leaked | Someone spends the credit | Medium | Token only in an environment variable, never in code; rotate if exposed |
| Cost overrun | Unexpected spending | Low | Result cap, cost cap, free-plan hard stop |
| Legal / platform terms | Complaint or account action | Low | Public data only, no login, small research volume, no reposting (see section 11) |
| Personal data in results | Privacy issue | Low | Output files kept private and excluded from version control |

## 11. Legal, privacy and ethics

- Only **public** data is collected, without logging in to any account.
- Results contain public usernames and bios. Files are kept private, excluded from Git, and deleted when no longer needed.
- TikTok's terms generally restrict automated collection; legal treatment of scraping public data varies by country. Usage is kept small and for research. This is not legal advice; the supervisor may wish to confirm the organisation's position.
- Competitors' videos are **studied for patterns only**. They are never downloaded for reuse, reposted or copied shot for shot.

## 12. Success criteria

| Criterion | Target | Status |
|---|---|---|
| Collect complete data for chosen accounts | ≥ 95% of requested videos returned | ✅ 60 of 60 |
| Automated tests pass | 100% | ✅ 8 of 8 |
| Monthly cost within free credit | ≤ $5 | ✅ about $0.30 used |
| Produce actionable findings | At least 3 clear patterns | ✅ 5 patterns found |
| Business impact (after content plan is used) | More DMs / trial sign-ups vs previous month | To be measured |

## 13. Decisions requested from the supervisor

1. **Approve Phase 2** (Instagram + comments, about 1–2 weeks, within free credit).
2. **Platforms:** TikTok and Instagram only, or Facebook as well?
3. **Market:** Itahari only, or include larger Nepali fitness accounts for comparison?
4. **Use:** internal research for one gym, or a service for several gym owners? (A service needs per-client reports and a review of terms.)
5. **Budget ceiling** if usage grows beyond the free $5 per month.

## Appendix A: How to run

```powershell
# Set the Apify API token (Apify Console > Settings > API & Integrations)
$env:APIFY_TOKEN = "your_token"

# Run the automated tests (free, offline)
.\mvnw -q test -Dtest=OutlierAnalysisTest

# Scrape 20 videos from each of 3 accounts (~$0.22)
.\mvnw -q compile exec:java "-Dexec.args=--profiles=thebyayamshalaofficial,pinnaclefitnessitahari,planet.fitness_itahari --per-account=20"

# Re-analyse saved data (free)
.\mvnw -q compile exec:java "-Dexec.args=--from-file=research-output/raw_2026-12-02_14-38-37.json"
```

Full instructions: `docs/competitor-video-research-guide.md`.
