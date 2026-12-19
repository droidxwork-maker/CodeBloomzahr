# Visual Harmony, 400-Scenario Router & Multi-Stage Choreography (Master Director v3)

Read this master guide before editing ANY video. Always combine it with 1–2 matching genre playbooks so every visual, chart, draw-on shape, kinetic line, camera move, transition, and SFX feels authored by a senior human editor.

## 1. Unified Color Harmony & Progress Bar Sync
- Pick **ONE `color_theme`** matching footage tone (`CYBER_NEON`, `TECH_BLUE`, `GAMING_FIRE`, `EDITORIAL_WARM`, `LUXURY_GOLD`, `EMERALD_CREATOR`, `VIOLET_PULSE`, `MINIMAL_CLEAN`).
- Keep `progress_bar.auto_sync_color=true` so progress bar accent matches subtitle/theme accent automatically.
- Use semantic trend colors intentionally: Emerald (`#00E5A3`) for growth/rise/checkmarks/pros; Crimson (`#FF4757`) for decline/crash/reject-X/cons; Amber (`#FFD43B`) for highlights/hooks/warnings.

## 2. Anti-Static-Quote Rule (CRITICAL!)
- **NEVER dump spoken punchlines into repetitive static `QUOTE_FRAME` boxes!**
- When the speaker says a bold, memorable, or contrarian sentence:
  - Use **`kinetic_statement`** macro (`mode="WORD_BY_WORD_POP"`, `WORD_SLIDE_UP`, `WORD_BLUR_IN`, `STACKED_IMPACT`, `HIGHLIGHT_WIPE`, or `WAVE_STAGGER`) with `omit_subtitles=true` so words animate cleanly one-by-one and fade out smoothly.
  - For emotional climaxes or high-retention hooks, use **`solo_word_slam`** (ONE punchy word flashes at a time, fading cleanly before the next).
- Reserve `QUOTE_FRAME` ONLY for attributed quotes from a third party (e.g., citing a famous book or CEO with `subtitle="— Author"`).

## 3. Multi-Stage Choreography Rule (Enter → Hold → Act → Synced Exit)
Do NOT leave static cards sitting awkwardly when a sentence has a **twist** (e.g., *"You don't need Math or English!"*). Always choreograph the timing:
1. **Enter** (`start_ms`): cards slide/pop into symmetric face-flanking positions (`0.24`, `0.76` on 16:9; upper side-safe anchors on 9:16).
2. **Hold** (`+1.0s to +1.8s`): give the viewer time to read the concepts.
3. **Act / Stamp** (`stamp_at_ms` or `stamp_delay_ms`): card dims slightly (`dim_on_stamp=true`) while **`REJECT_X`**, **`STRIKETHROUGH`**, or **`APPROVE_CHECK`** draws smoothly over the card with `PathMeasure` + matching SFX (`GLITCH_ZAP` / `DING`).
4. **Synced Exit** (`end_ms`): ALL paired cards and their stamps share the exact same `end_ms` so they fade out together cleanly at the end of the spoken phrase.
- Shortcut: use **`apply_macros: [{macro:"myth_bust_cards", ...}]`** in ONE call!

## 4. Master 400+ Scenario Moment-to-Graphic Router
Scan the transcript sentence-by-sentence and map **every meaningful beat** to the right visual family:

| Narrative Moment / Beat Family | Primary Visual / Macro | Shapes / VFX | Camera & Transition | SFX |
|---|---|---|---|---|
| 0–3s Viral Opening Hook | `hook_slam` OR `solo_word_slam` | `GLOW_FLASH` | `PUNCH_IN_ZOOM` | `BOOM_SOFT` |
| Debunking Myths / "You don't need X or Y" | `myth_bust_cards` (GLASS_CARD + delayed `REJECT_X`) | `CROSS_OUT_X` (built-in stamp) | subtle zoom | `WHOOSH` + `GLITCH_ZAP` |
| Dollar / Inflation / Stock / Price Crash | `market_trend_chart` (`LINE_DECLINE` / `CANDLE_PULSE`) | `ARROW_DECLINE` | `MICRO_SHAKE` (if sharp) | `WHOOSH` + `DRAMATIC_THUD` |
| Growth / Profit / Audience Surge | `market_trend_chart` (`LINE_RISE`) | `ARROW_RISE` + `SPARKLE_BURST` | `PUNCH_IN_ZOOM` | `WHOOSH` + `CASH_CHIME` |
| Comparing 2 Tools / AI Models / Products | `vs_battle_card` OR `metric_comparison_bars` | `SPARKLE_BURST` | `SLIDE_WIPE_LEFT` | `WHOOSH` + `DING` |
| Pros vs Cons / Do vs Don't | `pro_con_split` (auto check + X stamps) | built-in stamps | — | `DING` + `GLITCH_ZAP` |
| Big Metric / % / Price / Stat | `number_counter_pop` OR `DONUT_PROGRESS` / `SEMI_GAUGE` | `FOCUS_RING` | `PUNCH_IN_ZOOM` | `CASH_CHIME` / `DING` |
| Step-by-Step / Action List (2–4 items) | `checklist_reveal` (staggered checkmarks) | built-in `APPROVE_CHECK` | — | `POP` |
| Code / AI Prompt / CLI Command | `code_terminal_reveal` (`CODE_WINDOW`/`TERMINAL_CARD`) | `SCANLINE_HUD` | — | `TYPING_BURST` |
| Pointing to Screen / Evidence / UI Detail | `circle_focus_callout` OR `pip_spotlight` | `SPOTLIGHT_DIM` + `CIRCLE_LOOP` | `PUNCH_IN_ZOOM` | `POP` |
| Connecting Two Ideas / Cause → Effect | `callout_arrow_link` | `ARROW_CURVED` | — | `WHOOSH` |
| Punchline Statement / Core Insight | `kinetic_statement` (`WORD_BY_WORD_POP` / `HIGHLIGHT_WIPE`) | — | — | `POP` |
| Epic Climax / Trailer Bass Drop | `epic_drop_impact` | `CINEMA_LETTERBOX` + `IMPACT_SHOCKWAVE` + `EMBERS_RISE` | `PUNCH_IN_ZOOM` | `BOOM_SOFT` + `DRAMATIC_THUD` |
| Shock / Fail / Plot Twist / Comedy Beat | `shock_emphasis` | `SPEED_LINES` / `CHROMATIC_GLITCH` | `MICRO_SHAKE` + `GLITCH_CUT` | `DRAMATIC_THUD` |
| Chapter / Topic Change | `chapter_title_card` (`CHAPTER_PILL`/`NUMBER_STEP`) | — | `WHIP_PAN_LEFT` | `WHOOSH` |
| Documentary Year / Historical Event | `TIMELINE_NODE` callout | `UNDERLINE_SWEEP` / `FILM_GRAIN` | `KEN_BURNS_DRIFT` | `CLICK` |
| Rating / Final Verdict / Review Score | `star_rating_meter` OR `SEMI_GAUGE` | `CONFETTI_BURST` / `SPARKLE_BURST` | — | `SUCCESS_CHORD` |
| Calm / Emotional / Vulnerable Sentence | Clean subtitle + space to breathe | optional `LIGHT_LEAK_WARM` / `FLOATING_PARTICLES` | `SLOW_PULL_OUT` + `CROSS_DISSOLVE` | (silence) |

## 5. Face-Aware Safe Placement & Anti-Clutter Budget
- Always run `video_analyze_scenes` first to read the speaker's face box.
- **16:9 Landscape YouTube**: Place charts in the widest unobstructed side space (`x=0.22..0.28` or `x=0.72..0.78`, `y=0.32..0.52`). Place symmetric dual cards at `(0.24, y)` and `(0.76, y)` flanking the face.
- **9:16 Vertical Reels/Shorts/TikTok**: Keep ALL graphics within `x <= 0.84` when `y > 0.45` (right button rail) and `y <= 0.85` (bottom UI). Put charts above the speaker's head (`x=0.50, y=0.20..0.28, width=0.76`) or centered clean space.
- **Pacing budget**: At most **1 cohesive focal visual + 1 subtitle** simultaneously (dual symmetric cards count as 1 unit). Space heavy VFX at least **3s** apart. Do NOT edit every single second — leave clean breathing beats so impact moments POP.
- **Mandatory Audit**: Check `quality_issues` returned by `video_edit_timeline` (fix `CALLOUT_OVERLAP`, `CHART_CALLOUT_OVERLAP`, `STATIC_QUOTE_OVERUSE`, `PROGRESS_BAR_COLOR_MISMATCH`, `REELS_UI_SAFE_ZONE`) and run `video_preview_frame` + `BATCH_PREVIEW_QA` when Vision is configured.
