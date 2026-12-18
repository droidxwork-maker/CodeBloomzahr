# Playbook: Tutorial & Step-by-Step Guide

## Goal
Maximize clarity, comprehension, and perceived polish so learners immediately follow every step without distraction.

## Visual & Motion Recipe
- **Intro Hook**:
  - Suppress subtitles for the short title sentence (`omit_subtitle_ranges`) if displaying a clean hero headline card (`EDITORIAL_CARD` or `GLASS_CARD`) in a face-free zone, plus `SOFT`/`GLOW_FLASH` + `SPARKLE` SFX.
- **Numbered Steps**:
  - Whenever the transcript transitions ("first", "second", "step 2", "اول", "دوم", "مرحله"), add a `NUMBER_STEP` callout (`badge_number="01"`, `"02"`, ...) anchored cleanly in `TOP_LEFT` or `TOP_RIGHT` away from the speaker's face, with `SLIDE_DOWN` animation and a subtle `CLICK` or `POP` SFX.
- **Pointing & On-Screen Demos**:
  - Use `video_analyze_frames_vision` on demo moments to locate what UI button, prop, or screen area the creator shows.
  - Anchor a `POINTER_CALLOUT` or `FOCUS_RING` VFX directly onto the target coordinates returned by Vision.
- **Subtitles**:
  - Keep clean readable subtitles (`VAZIRMATN_BOX` or `MODERN_CLEAN`, `WORD_POP` or `FADE`) synced accurately with speech.
- **Audio Clarity**:
  - Always `auto_duck_on_speech=true` with low background music (`0.18–0.28`).
