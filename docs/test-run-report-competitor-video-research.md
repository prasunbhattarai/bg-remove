# Test Run Report: Competitor Video Research Using Apify


---

## 1. Summary

The Phase 1 tool was tested in three stages: automated unit tests, live runs against the Apify API, and a field test on three gyms in Itahari.

| Stage | Result |
|---|---|
| Unit tests | **8 of 8 passed** |
| Live API runs | **6 runs; 5 succeeded.** 1 failed on a configuration limit, which was fixed |
| Defects found | **2**, both fixed and covered by new tests |
| Field test | **60 of 60 videos** collected from 3 Itahari gyms |
| Total cost | **About $0.30** of the $5 free monthly credit |

**Conclusion:** the tool works end to end and is ready for Phase 2. The field test produced five clear content patterns for the Itahari market (section 7).

## 2. Test objectives

1. Confirm the analysis calculations are correct (outlier score, rates, baseline rules).
2. Confirm the tool can call Apify, receive data, and handle errors (private, missing or empty accounts).
3. Confirm cost controls work.
4. Confirm the output (report and CSV) is correct and usable.
5. Run a real field test on local competitors and check that the findings are useful.

## 3. Test environment

| Item | Value |
|---|---|
| OS | Windows 11 |
| Java | OpenJDK 17.0.20.1 |
| Build | Maven wrapper (`mvnw`) |
| Apify plan | Free ($5 monthly credit) |
| Apify Actor | `clockworks/tiktok-scraper` (from $3.70 per 1,000 results) |
| Code | Package `com.udaan.research` |

## 4. Unit tests

**Command:** `.\mvnw -q test -Dtest=OutlierAnalysisTest`. Offline, no Apify cost.

**Result:** `Tests run: 8, Failures: 0, Errors: 0, Skipped: 0`.

| # | Test | What it checks | Result |
|---|---|---|---|
| U1 | `outlierScoreIsViewsOverAccountMedian` | 5,000 views on an account with a usual 1,000 scores 5.0×; share and save rates are correct | ✅ Pass |
| U2 | `accountsWithTooFewVideosGetNoOutlierScore` | An account with 1 video gets no outlier score, but views per follower is still calculated | ✅ Pass |
| U3 | `pinnedVideosAreLeftOutOfTheMedian` | Old pinned hits don't raise the account's baseline | ✅ Pass |
| U4 | `adsAreLeftOutOfTheMedianWhenEnoughOrganicVideosRemain` | Paid-boost videos are excluded from the baseline when possible | ✅ Pass |
| U5 | `accountThatBoostsMostPostsFallsBackToAllVideos` | An account that boosts almost every post still gets scores (regression test for defect D2) | ✅ Pass |
| U6 | `parsesVideoItemsAndSkipsErrorAndEmptyProfileItems` | Apify data is read correctly; private and empty profiles are skipped with a reason | ✅ Pass |
| U7 | `inputTurnsOffPaidDownloads` | Paid video downloads are off by default | ✅ Pass |
| U8 | `csvEscapesQuotesNewlinesAndFormulas` | Captions with quotes, line breaks or formula-like text can't break the spreadsheet | ✅ Pass |

## 5. Live API test runs

| Run | Purpose | Input | Result | Cost (approx.) |
|---|---|---|---|---|
| L1 | Manual check of data quality (Apify website) | Placeholder names `gymaccount1–3` + `#gymmotivation`, 20 each | ✅ 32 rows. 12 unusable (see note), 20 usable hashtag videos | $0.12 |
| L2 | First code run with a low cost cap | `gymshark` + `#gymmotivation`, 10 each, cap $0.10 | ❌ Rejected by Apify (defect D1) | $0.00 |
| L3 | Repeat with a valid cap | Same, cap $0.50 | ✅ 20 videos. Revealed defect D2 | $0.07 |
| L4 | Re-analysis of L3 after the D2 fix (offline) | Saved raw data | ✅ Correct outlier scores (top video 27×) | $0.00 |
| L5 | Check Itahari gym usernames | 3 gyms, 1 video each | ✅ All 3 usernames valid | $0.01 |
| L6 | **Field test** | 3 Itahari gyms, 20 videos each | ✅ **60 of 60 videos**, all organic | $0.22 |

**Note on L1:** the example usernames were not replaced with real ones before the run. They happened to be real, unrelated accounts, so their rows were useless. Lesson: always confirm the account list before a run.

## 6. Defects found and fixed

| ID | Defect | Found in | Cause | Fix | Verified by |
|---|---|---|---|---|---|
| D1 | Run rejected: "Maximum cost per run is less than the allowed minimum of $0.50" | L2 | Apify requires a cost cap of at least $0.50 | Default cap set to $0.50; lower values are raised to $0.50 with a warning | L3 succeeded |
| D2 | A real account (Gymshark) with 10 videos received **no** outlier scores | L3 | 9 of its 10 videos were paid ads; ads were excluded from the baseline, leaving only 1 video | If fewer than 5 non-boosted videos remain, the baseline uses all non-pinned videos; ads are marked `[ad]` in the report | L4 + unit tests U4, U5 |

**Other observations (not defects):**
- The Windows console may show emojis and Nepali text as `?`; the CSV stores them correctly (UTF-8).
- Apify's synchronous mode times out after 300 seconds. 60 videos completed well within this; very large runs should be split.

## 7. Field test: Itahari gyms

### 7.1 Setup

| Item | Value |
|---|---|
| Accounts | The Byayamshala (`thebyayamshalaofficial`), Pinnacle Fitness (`pinnaclefitnessitahari`), Planet Fitness (`planet.fitness_itahari`) |
| How found | Web search for gyms in Itahari; usernames checked with run L5 |
| Videos | Latest 20 per gym, pinned excluded = 60 |
| Data files | `research-output/raw_2026-12-02_14-38-37.json`, `research-output/video_report_2026-12-02_14-38-37.csv` |
| Paid ads / sponsored / pinned | None (all 60 organic) |

### 7.2 Account overview

| | The Byayamshala | Pinnacle Fitness | Planet Fitness |
|---|---|---|---|
| Followers | 286,300 | 817 | 203 |
| Period covered by 20 videos | 24 Nov – 2 Dec | 2 Aug – 1 Dec | 14 Jul – 21 Oct |
| Posting rate | ~20 per week | ~1 per week | ~1.4 per week; none since 21 Oct |
| Median views | 4,291 | 1,820 | 3,222 |
| Median views ÷ followers | 0.015 | 2.2 | 15.9 |
| Median length | 22 s | 27 s | 32 s |
| Like rate | 7.4% | 3.9% | 2.9% |
| Share rate | 0.08% | 0.12% | 0.18% |
| Save rate | 0.15% | 0.07% | 0.05% |
| Trend (first 10 → last 10 videos, median views) | 4,820 → 4,170 | 2,182 → 1,094 | 2,454 → 3,660 |

### 7.3 Outliers (3× or more of the gym's own median)

| Score | Gym | Views | Content | Posted (Nepal time) |
|---|---|---|---|---|
| 4.4× | Byayamshala | 18,700 | "Fun time after leg day 😂": humour | 07:26 |
| 4.3× | Byayamshala | 18,300 | Workout clip, address caption, trending sound | 07:20 |
| 3.9× | Planet Fitness | 12,700 | "That one group of boys who can't do anything alone": relatable humour, 86 shares | 06:55 |
| 3.6× | Byayamshala | 15,500 | Workout clip, hashtags only | 07:56 |

Near-outliers (2–3×): Pinnacle's Dashain 50%-off video (59 shares), Pinnacle's Zumba class, Planet's "dinosaur" member interview, Byayamshala's Friday cardio class.

### 7.4 Findings

Formats were tagged from video captions; times are Nepal time.

**F1. Humour and relatable situations perform above average.**

| Format | Median score | Videos |
|---|---|---|
| Offer / promotion (as video) | 1.56× | 3 |
| Group class (Zumba, cardio, yoga) | 1.54× | 5 |
| Humour / relatable gym situation | 1.47× | 13 |
| Workout clip + address/phone caption | 0.93× | 25 |
| Festival / notice | 0.81× | 4 |
| Motivation quote | 0.73× | 10 |

**F2. Early-morning posts perform best.**

| Posted | Median score | Videos |
|---|---|---|
| 05:00–09:00 | 1.31× | 21 |
| 09:00–13:00 | 0.93× | 21 |
| 13:00–17:00 | 0.88× | 7 |
| 17:00–24:00 | 0.84× | 11 |

**F3. Offers and classes get shared, but only as videos.** Pinnacle's Dashain offer video had the highest share count at that gym (59). Planet's Dashain offer as an image slideshow scored 0.3×.

**F4. Image slideshows perform worst.** Planet's three slideshows (notice, offer, greeting) were the three lowest-scoring videos of all 60 (0.2–0.4×). Festival content filmed as real events did better (1.2–1.5×).

**F5. Posting volume alone does not win.** Byayamshala posts about 20 times a week but each video reaches about 1.5% of its followers, and it is rarely shared. Pinnacle's views halved over four months using the same format. Planet reached about 16 views per follower with humour, then stopped posting.

### 7.5 Opportunities identified

1. Funny, local content is proven to work in Itahari, and its leading producer has stopped posting.
2. No gym posts useful content (tips, form corrections, nutrition), which shows in the low save rates (0.05–0.15%).
3. Early morning is under-used by Pinnacle; afternoons are over-used by Byayamshala.
4. Very few captions ask viewers to comment, tag or share.

### 7.6 Limitations

- **Small sample:** 60 videos from 3 gyms. Findings are hypotheses to test, not proven rules.
- **Format tags were assigned from captions,** not by watching every video; several top Byayamshala videos have no descriptive caption, so the reason for their success must be checked by watching them.
- **Snapshot:** numbers are as of 2 December 2026; recent videos are still gaining views.
- **Views are not members:** the data says nothing about sign-ups.
- **TikTok only;** Instagram and Facebook not yet covered.

## 8. Cost

| Run | Approx. cost |
|---|---|
| L1 (website) | $0.12 |
| L2–L5 | $0.08 |
| L6 (field test) | $0.22 |
| **Total** | **about $0.30 of $5.00** |

Figures are estimates from the published rate; the exact amount is shown in Apify Console under Billing → Usage.

## 9. Security note

During testing, the Apify API token was shared in a working chat session. It must be **deleted and replaced** in Apify Console (Settings → API & Integrations) before further use. The code itself never stores the token; it reads it from an environment variable.

## 10. Recommendations

1. **Approve Phase 2:** add Instagram Reels and comment collection (the Pinnacle Instagram account `pinnacle___fitness` was found in its TikTok bio).
2. **Run a 4-week content test** based on the findings: 4–5 videos per week posted 06:30–08:00, mixing humour, group classes, useful tips and video offers, each with a clear call to action. Then run the tool on the gym's own account to measure the effect.
3. **Track business results** (DMs, calls, walk-ins) alongside views.
4. **Re-run the competitor scrape monthly** (about $0.22) to follow trends.
5. **Rotate the API token** (section 9).

## 11. Conclusion

All test objectives were met. The tool collected complete data, calculated scores correctly, handled errors and stayed well within budget. Two defects were found during live testing; both were fixed and are now covered by automated tests. The field test on three Itahari gyms produced five clear, actionable patterns. The tool is ready for Phase 2.

## Appendix A: Evidence files

| File | Contents |
|---|---|
| `target/surefire-reports/com.udaan.research.OutlierAnalysisTest.txt` | Unit test results |
| `research-output/raw_2026-12-02_14-02-22.json` | Raw data from run L3 |
| `research-output/raw_2026-12-02_14-14-41.json` | Raw data from run L5 |
| `research-output/raw_2026-12-02_14-38-37.json` | Raw data from the field test (L6) |
| `research-output/video_report_2026-12-02_14-38-37.csv` | Field test spreadsheet |
| `dataset_tiktok-scraper_2026-12-02_08-10-00-089.csv` | Export from run L1 |

Data files contain public account data from third parties and are excluded from version control. They are available on request.

## Appendix B: Commands used

```powershell
.\mvnw -q test -Dtest=OutlierAnalysisTest
.\mvnw -q compile exec:java "-Dexec.args=--profiles=gymshark --hashtags=gymmotivation --per-account=10"
.\mvnw -q compile exec:java "-Dexec.args=--from-file=research-output/raw_2026-12-02_14-02-22.json"
.\mvnw -q compile exec:java "-Dexec.args=--profiles=thebyayamshalaofficial,pinnaclefitnessitahari,planet.fitness_itahari --per-account=1 --min-videos=1"
.\mvnw -q compile exec:java "-Dexec.args=--profiles=thebyayamshalaofficial,pinnaclefitnessitahari,planet.fitness_itahari --per-account=20"
```
