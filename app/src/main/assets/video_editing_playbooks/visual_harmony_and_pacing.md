# Visual Harmony, Scenario Router & Multi-Stage Choreography (Master Director v4)

Read this master guide before editing ANY video. Use `video_read_editing_playbook(action="recommend", query=..., ...)` to pick 1–2 conflict-free genre playbooks matched to the transcript, detected faces, numbers/charts, and screen content.

## 1. Unified Color Harmony, Luminance Contrast & Progress Bar Sync
- Pick **ONE `color_theme`** matching footage tone (`CYBER_NEON`, `TECH_BLUE`, `GAMING_FIRE`, `EDITORIAL_WARM`, `LUXURY_GOLD`, `EMERALD_CREATOR`, `VIOLET_PULSE`, `MINIMAL_CLEAN`) and optional `color_grade.preset` (11 presets including `TEAL_ORANGE_CINEMA`, `MOODY_DOC`, `CLEAN_PODCAST`, `CYBER_NIGHT`, `MATTE_FADE`).
- Keep `progress_bar.auto_sync_color=true`. For tutorials/listicles, set `segmented_chapters` (`2..12`) and `show_step_label=true`.
- Respect `entity_memory.lighting_profile` (`LIGHT` vs `DARK` text tone, `needs_scrim`): never place dark accents on dark scenes or overly pale accents on bright daylight footage (`LOW_LIGHTING_CONTRAST` check).
- Use semantic colors consistently: Emerald (`#00E5A3`) for rise/approve/pro; Crimson (`#FF4757`) for decline/reject-X/con; Amber (`#FFD43B`) for highlights/hooks/warnings.

## 2. Vision Entity Memory & Famous Face Confidence Gate (CRITICAL!)
- Always run `video_analyze_frames_vision` across key windows so `project.entity_memory` tracks `recognized_people`, `visible_entities`, `emotion_cues`, `visible_text`, and `lighting_profile`.
- **Hard confidence gate (`>= 0.75`)**: Only create a `person_intro_card` (`PERSON_INTRO`) when `confidence >= 0.75` AND the person has not already been introduced (`DUPLICATE_PERSON_INTRO` guard).
- **Never guess private individuals** or blurry faces. Keep naming consistent across later windows using the prompt context returned by `entity_memory`.

## 3. Anti-Static-Quote, Reading-Time & Anti-Repetition Rules
- **No static quote stacks**: Use `kinetic_statement` or `solo_word_slam` for bold spoken punchlines (`omit_subtitles=true`). Reserve `WAVEFORM_QUOTE` (`podcast_waveform_quote`) for crisp podcast quotes and `QUOTE_FRAME` only for attributed third-party quotes.
- **Persian/RTL & Latin Reading-Time Formula**: Any callout with 4+ words must stay on screen at least **`450ms + 385ms * word_count`** (min `1000ms`). Fix every `READ_TIME_TOO_SHORT` warning!
- **Anti-Repetition Rule**: Never repeat the exact same transition, camera move (within 12s), or SFX (within 8s) 3 times consecutively (`REPETITIVE_EFFECT_OR_MACRO` check). Alternate zoom/drift/static breathing beats and complementary SFX.

## 4. Catalog Summary (v4)
- **25 Playbooks** (`index.json` v4.0 with `category`, `priority`, `recommended_theme`, `recommended_pacing`, `pairs_with`, `avoid_with`)
- **25 Macros** (incl. `person_intro_card`, `source_citation_pill`, `before_after_split`, `news_ticker_bar`, `podcast_waveform_quote`, `chapter_step_indicator`)
- **14 Charts** (incl. `FUNNEL_CHART`, `PIE_BREAKDOWN`, `HORIZONTAL_TIMELINE`, `SCORECARD_TABLE`)
- **26 Callout Frames** (incl. `PERSON_INTRO`, `SOURCE_CITATION`, `NEWS_TICKER`, `WAVEFORM_QUOTE`)
- **23 VFX** (incl. `EDGE_COLOR_FLASH`, `FILM_SCRATCH_DUST`, `PRISM_ABERRATION`, `RADIAL_BLUR_FOCUS`)
- **11 Color Filters** (incl. `TEAL_ORANGE_CINEMA`, `MOODY_DOC`, `CLEAN_PODCAST`, `CYBER_NIGHT`, `MATTE_FADE`)
- **8 Camera Moves** (incl. `SNAP_CRASH_ZOOM`, `HANDHELD_DRIFT`, `DUTCH_TILT`)
- **29 Procedural SFX** (incl. `PAPER_FLIP`, `NOTIFICATION_PING`, `CAMERA_FOCUS_BEEP`, `LOW_TENSION_DRONE`, `SOFT_CLAP`)

## 5. Few-Shot Gold Recipes
- **Recipe A — Famous Person Mentioned at 00:08 (`conf=0.89`)**:
  `apply_macros: [{macro:"person_intro_card", start_ms:8000, end_ms:11400, name:"...", role:"...", y_fraction:0.72}]` + optional `HORIZONTAL_TIMELINE` later if discussing career milestones.
- **Recipe B — Debunking a Claim with Evidence**:
  `myth_bust_cards` (4s, synced exit) → `source_citation_pill` (3s, `PAPER_FLIP`) → `before_after_split` (3.2s).
- **Recipe C — App Demo / Walkthrough**:
  `progress_bar: {enabled:true, segmented_chapters:4, show_step_label:true}` + `chapter_step_indicator` at each step + `pip_spotlight` + `SNAP_CRASH_ZOOM` (`zoomAmount=1.24`).
- **Recipe D — Multi-Speaker Podcast Highlight**:
  `color_grade.preset="CLEAN_PODCAST"` + `person_intro_card` once per guest + `podcast_waveform_quote` on the sharpest insight + `HANDHELD_DRIFT` for subtle motion.

## 6. Master Moment-to-Graphic Router
| Narrative Moment / Beat Family | Primary Visual / Macro | Shapes / VFX | Camera & Transition | SFX |
|---|---|---|---|---|
| 0–3s Viral Opening Hook | `hook_slam` OR `solo_word_slam` | `GLOW_FLASH` / `EDGE_COLOR_FLASH` | `PUNCH_IN_ZOOM` / `SNAP_CRASH_ZOOM` | `BOOM_SOFT` |
| Famous Person / Guest First Shot (`conf >= 0.75`) | `person_intro_card` | subtle `LIGHT_LEAK_WARM` | gentle `PUNCH_IN_ZOOM` | `SWIPE_SOFT` |
| Citing Study / News Source / Reference | `source_citation_pill` | — | static / `CROSS_DISSOLVE` | `PAPER_FLIP` |
| Breaking Headline / Live Update | `news_ticker_bar` | `EDGE_COLOR_FLASH` | `SLIDE_WIPE_LEFT` | `NOTIFICATION_PING` |
| Podcast / Interview Memorable Quote | `podcast_waveform_quote` | — | `HANDHELD_DRIFT` | `SWIPE_SOFT` |
| Before vs After / Old vs New | `before_after_split` | built-in check + arrow | `SPLIT_CURTAIN` | `SWIPE_SOFT` + `DING` |
| Conversion Funnel / Retention Drop | `FUNNEL_CHART` | — | static | `POP` + `DING` |
| Market Share / Budget / Breakdown | `PIE_BREAKDOWN` | — | static | `SWIPE_SOFT` |
| History / Roadmap / Career Milestones | `HORIZONTAL_TIMELINE` | `FILM_SCRATCH_DUST` (optional) | `KEN_BURNS_DRIFT` | `CLICK` / `PAPER_FLIP` |
| Multi-Metric Specs / Ranking Score | `SCORECARD_TABLE` | `SPARKLE_BURST` | — | `SUCCESS_CHORD` |
| UI Button / Screen Detail Lock-On | `pip_spotlight` | `RADIAL_BLUR_FOCUS` / `FOCUS_RING` | `SNAP_CRASH_ZOOM` | `CAMERA_FOCUS_BEEP` |
| Suspense / Dramatic Reveal | `epic_drop_impact` | `CINEMA_LETTERBOX` + `PRISM_ABERRATION` | `DUTCH_TILT` | `LOW_TENSION_DRONE` + `SUB_DROP` |
| Beat Accent / Energetic List | `chapter_step_indicator` | `EDGE_COLOR_FLASH` | `WHIP_PAN_LEFT` | `SOFT_CLAP` / `NOTIFICATION_PING` |

## 7. Face-Aware Safe Placement & Mandatory QA
- Always run `video_analyze_scenes` first so `knownFaceBoxes` are persisted and checked for `FACE_OVERLAP`.
- **16:9**: Keep charts at `x=0.22..0.28` or `x=0.72..0.78`, `y=0.32..0.52`.
- **9:16**: Keep graphics `x <= 0.84` when `y > 0.45` and `y <= 0.85` (except `news_ticker_bar` when `omit_subtitles=true`).
- Review every item in `quality_issues` returned by `video_edit_timeline`: `CALLOUT_OVERLAP`, `CHART_CALLOUT_OVERLAP`, `FACE_OVERLAP`, `DUPLICATE_PERSON_INTRO`, `READ_TIME_TOO_SHORT`, `REPETITIVE_EFFECT_OR_MACRO`, `LOW_LIGHTING_CONTRAST`, `STATIC_QUOTE_OVERUSE`, `PROGRESS_BAR_COLOR_MISMATCH`, `REELS_UI_SAFE_ZONE`.
