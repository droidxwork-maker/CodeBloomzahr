# Playbook: High-Retention Reels / Shorts

## Goal
Win the first 3 seconds, eliminate dead air, and keep visual rhythm crisp for vertical 9:16 social feeds.

## Visual & Motion Recipe
- **Tight Pacing**:
  - Run `auto_cut_silences=true` (word-safe so syllables are never clipped).
  - Add subtle `progress_bar(enabled=true, position="TOP")` for watch-through retention.
- **0–3s Scroll-Stopper**:
  - Optionally omit bottom subtitles during the 2-word punchy hook (`omit_subtitle_ranges`) and place a giant centered kinetic title (`REELS_BOLD` / `GRADIENT_PILL`, `ZOOM_OUT` or `BOUNCE`) with `GLOW_FLASH` VFX and `BOOM_SOFT` SFX.
- **Body Subtitles**:
  - Short 2–4 word chunks with `KARAOKE_POP`, `MARKER_HIGHLIGHT`, or `REELS_BOLD` + `WORD_POP`.
- **Visual Beats**:
  - Use `video_analyze_scenes` + `video_analyze_frames_vision` on audio energy peaks (`peak_moments_ms`) to verify whether a visual beat deserves an icon badge (`HEXAGON` / `GLOW`), generated sticker, or `SPARKLE_BURST` + `POP`/`WHOOSH` SFX.
- **Call to Action**:
  - In the final 3–4 seconds if the speaker mentions subscribing/following/commenting, add a `SUBSCRIBE_CTA` pill + `DING` SFX.
