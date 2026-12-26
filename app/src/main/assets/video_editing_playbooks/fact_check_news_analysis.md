# Fact-Check, News Desk & Source Analysis Playbook

Use this playbook for **breaking news, investigative commentary, fact-checking claims, research breakdowns, and evidence-backed analysis**.

## 1. Attribution & Trust First
- Every statistic, quote, or external claim should carry a **`source_citation_pill`** (`SOURCE_CITATION` frame + `PAPER_FLIP` SFX) citing the organization, study, or year.
- Never fabricate citations, dates, percentages, or person names. Only label faces when Vision reports **`confidence >= 0.75`**.
- Use **`news_ticker_bar`** (`NEWS_TICKER` with live pulsing dot + `NOTIFICATION_PING` SFX) sparingly for headline summaries (`y=0.88`, auto-omits overlapping subtitles).

## 2. Structuring Claims vs Evidence
- For debunking false claims: use **`myth_bust_cards`** (enter → hold → red `REJECT_X` stamp + dim → synced exit) or **`before_after_split`**.
- For multi-source data breakdowns:
  - Proportions / shares → **`PIE_BREAKDOWN`**
  - Step/retention drops → **`FUNNEL_CHART`**
  - Chronology / event sequence → **`HORIZONTAL_TIMELINE`**
  - Side-by-side claim scoring → **`SCORECARD_TABLE`**

## 3. Tone, Grading & Pacing
- Theme: `TECH_BLUE` or `MINIMAL_CLEAN` with **`MOODY_DOC`** or **`MATTE_FADE`** color grade.
- Camera: measured **`PUNCH_IN_ZOOM`** on key revelations and subtle **`DUTCH_TILT`** only for dramatic tension moments.
- Verify Persian/RTL reading time carefully: every callout with 4+ words must satisfy `READ_TIME_TOO_SHORT` (`>= 450ms + 385ms * words`).
