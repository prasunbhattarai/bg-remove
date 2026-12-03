# Content Research Studio: How to Use

A local web page (HTML + Java) where you describe a client and what they want. The studio then finds videos in their topic, has AI watch the best and worst ones, reads the comments, and suggests what to post.

## Start it

```powershell
# Optional, only for live runs (replay mode needs nothing):
$env:APIFY_TOKEN = "your_apify_token"

.\mvnw -q compile exec:java "-Dexec.mainClass=com.udaan.research.studio.StudioServer"
```

Open **http://localhost:8090**. The server only accepts connections from this computer.

No other keys are needed. The "AI watches the video" step runs inside Apify (`tubetext/video-breakdown-ai`).

## Use it

1. **Your problem:** client name, goal ("get more female members"), audience, location.
2. **Where to look:**
   - TikTok search keywords and Instagram hashtags (local ones work best);
   - Google Trends terms and region (e.g. `NP`);
   - languages to keep, and words that mark off-target videos (other countries, brands).
3. **Run:**
   - **Replay (free):** uses the saved Nebula Gym data in `research-output/nebula-gym/`. Good for demos.
   - **Live:** runs on Apify. The page shows the estimated cost first. The run is refused if the estimate is over your budget, and every Apify run is capped.

The page shows each step as it runs, then the report:
- what to post (ideas, each with the evidence behind it);
- what's working and what isn't (winners vs under-performers);
- what the audience asks;
- search trends;
- the winning and under-performing videos with what the AI saw;
- top Instagram reels;
- cautions.

Past runs are listed on the left and saved in `research-output/studio/` (not committed).

## What happens in a run

| Step | Tool (Apify Actor) | List price |
|---|---|---|
| Market signals | `apify/google-trends-scraper` | $0.006 / term |
| Find TikTok videos | `clockworks/tiktok-scraper` (search) | $0.0037 / video |
| Find Instagram reels | `apify/instagram-hashtag-scraper` | $0.0026 / reel |
| Rank & pick | in Java: each video vs the median of **its own search** (not followers); winners ≥ 1.5×, under-performers ≤ 0.75× | free |
| AI watches the videos | `tubetext/video-breakdown-ai` | $0.03 / video |
| Read comments (on-target winners only) | `clockworks/tiktok-comments-scraper` | $0.00125 / comment |
| Compare & suggest | in Java: feature-by-feature winners vs under-performers; comment signals (questions, interest in joining, remarks on looks) | free |

Default settings cost about **$0.87 per run** (tested: Apify billed $0.868 for the same workload).

## Built-in safeguards (from testing)

- **The AI's own "why it worked" opinion is ignored.** In testing it praised videos that failed. Patterns come only from comparing winners with under-performers.
- **Off-target videos are excluded,** based on:
  - video language;
  - excluded words in the caption or anything the AI saw;
  - a website from another country in the video (e.g. `.co.ke` when researching Nepal).
- **Wrong-audience warning:** a winner whose comments are mostly about someone's looks is flagged and not used as a model for ideas.
- **"Not working" needs at least 3 under-performers;** otherwise the page says the sample is too small.

## Code

| File | Role |
|---|---|
| `src/main/java/com/udaan/research/studio/StudioServer.java` | Web server and API (`/api/jobs`, `/api/estimate`, `/api/status`) |
| `.../studio/Pipeline.java` | Runs the steps and records progress |
| `.../studio/Analysis.java` | Ranking, selection, winner-vs-loser patterns, comment signals |
| `.../studio/Suggestions.java` | Rule-based "what to post" ideas |
| `.../studio/DataSource.java` | Live (Apify) or Replay (saved files) |
| `.../studio/Prices.java`, `StudioRequest.java`, `Job.java` | Prices/estimate, input limits, saved job state |
| `src/main/resources/static/studio.html` | The page (all scraped text is inserted as plain text) |
| `src/test/java/com/udaan/research/studio/StudioAnalysisTest.java` | 9 unit tests |
