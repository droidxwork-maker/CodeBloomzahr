# Visual Harmony, Color Sync, Transitions & Pacing (Master Director Rules)

Read this guide whenever editing any video so every visual, color, effect, transition, and sound cue looks cohesive — like a human senior editor.

## 1. Unified Color Harmony (MANDATORY)
- **Pick ONE `color_theme`** that fits the footage & mood (`CYBER_NEON`, `TECH_BLUE`, `GAMING_FIRE`, `EDITORIAL_WARM`, `LUXURY_GOLD`, `EMERALD_CREATOR`, `VIOLET_PULSE`, `MINIMAL_CLEAN`).
- Use the `suggested_theme` returned by `video_analyze_scenes` as a strong starting hint based on the dominant color sampled from the video.
- **Progress Bar Color Sync (CRITICAL):** Whenever `progress_bar.enabled=true`, keep `progress_bar.auto_sync_color=true` so the progress bar **automatically matches the subtitle accent / color theme**. NEVER pair a clashing color (e.g., neon pink progress bar with green subtitles). If you set a custom `color_hex`, match `subtitle_accent_color_hex` exactly.

## 2. Anti-Clutter Budget & Pacing
- Maximum **1 primary focal graphic + 1 subtitle** visible at the same time (split comparison cards count as 1 cohesive unit).
- Space heavy VFX (`GLOW_FLASH`, `SPEED_LINES`, `CONFETTI_BURST`, `CHROMATIC_GLITCH`) at least **3 seconds apart**.
- Never stack multiple loud transitions back-to-back. Good rule: **1 transition per major topic shift or every 8–15 seconds**.
- Respect **Reels/Shorts 9:16 UI safe zones**: keep important callouts and counters at `y_fraction <= 0.85` and avoid the right icon rail (`x_fraction <= 0.84` when `y_fraction > 0.45`).

## 3. Moment-to-Effect Decision Matrix
| Story Moment | Visual / Macro | VFX | Camera | Transition | SFX |
| --- | --- | --- | --- | --- | --- |
| 0–3s Opening Hook | `hook_slam` macro (suppress subtitle) | `GLOW_FLASH` | `PUNCH_IN_ZOOM` | — | `BOOM_SOFT` |
| Product / AI Comparison | `vs_battle_card` macro | `SPARKLE_BURST` | subtle drift | `SLIDE_WIPE_LEFT` | `WHOOSH` + `DING` |
| New Topic / Chapter | `chapter_title_card` macro | — | — | `WHIP_PAN_LEFT` / `SLIDE_WIPE_RIGHT` | `WHOOSH` |
| Big Metric / Price / % | `number_counter_pop` macro | `FOCUS_RING` | `PUNCH_IN_ZOOM` | — | `CASH_CHIME` / `DING` |
| Final Rating / Score | `star_rating_meter` macro | `SPARKLE_BURST` / `CONFETTI_BURST` | — | — | `SUCCESS_CHORD` |
| Shock / Plot Twist / Fail | `shock_emphasis` macro | `SPEED_LINES` | `MICRO_SHAKE` | `GLITCH_CUT` | `DRAMATIC_THUD` |
| Pointing to Screen / PIP | `pip_spotlight` macro | `FOCUS_RING` | `PUNCH_IN_ZOOM` | — | `POP` |
| Suspense / Build-up | subtle caption | `VIGNETTE_PULSE` | `KEN_BURNS_DRIFT` | `FLASH_WHITE` | `RISER` -> `CAMERA_SHUTTER` |
| Calm / Emotional Line | clean `EDITORIAL_CARD` subtitle | `FLOATING_PARTICLES` / `CINEMA_LETTERBOX` | `SLOW_PULL_OUT` | `DIP_TO_BLACK` / `CROSS_DISSOLVE` | (none or soft `CLICK`) |

## 4. When NOT to Edit
- If the speaker delivers a sincere, calm, or emotional sentence with no topic change, keep the frame clean. Good taste means knowing when to hold back.
- Before exporting, check `quality_issues` returned by `video_edit_timeline` AND run `video_analyze_frames_vision(mode="BATCH_PREVIEW_QA", timestamps_ms=[...])` when Vision is configured.
