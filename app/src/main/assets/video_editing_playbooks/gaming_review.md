# Playbook: Gaming Showcase & Review

## Goal
Make gaming commentary feel dynamic and intentional—especially when the creator already embedded a gameplay Picture-in-Picture (PIP) box or split-screen inside the raw video.

## Story Analysis Rules
1. Scan the STT transcript for every moment a **game title**, **mechanic**, **rating/score**, or **pros/cons** is spoken.
2. Notice whether the speaker is introducing a game while referencing footage on screen ("look at this", "this game", game name mention).

## Visual & Motion Recipe
- **Locate the Gameplay Box with Vision Grid**:
  - For every major game mention, call `video_analyze_frames_vision(start_ms, end_ms, frame_count=3)` so the Vision model inspects the coordinate-gridded frame and returns the **exact normalized bounding box** (`left, top, right, bottom`) of the embedded gameplay window.
  - Anchor the game title card **centered right above the top edge of the gameplay box** (or inside the clearest safe corner adjacent to it), NOT randomly in the middle of the screen!
- **Dual Reinforcement (Subtitle + Graphic Title)**:
  - Keep bottom speech subtitles active (`REELS_BOLD` or `MARKER_HIGHLIGHT`) so viewers following muted still see the full sentence.
  - Simultaneously pop the **game title** in a crisp frame (`NEON_FRAME`, `RIBBON_TAG`, or `LOWER_THIRD`, `animation="BOUNCE"` or `"SLIDE_DOWN"`) above the gameplay box, paired with a `WHOOSH` or `POP` SFX.
- **Hype / Rating Moments**:
  - When a score or verdict is announced (e.g., "9/10", "must play"), place a `STAT_KPI` badge + `FOCUS_RING` or `SPARKLE_BURST` VFX + `DING` SFX.
- **Optional Pacing**:
  - Enable a sleek `progress_bar` along the bottom/top edge (`#00E5A3` or matching game vibe) for Shorts/Reels.
- **Visual Check**:
  - Call `video_analyze_frames_vision(mode="PREVIEW")` on the gameplay title timestamp to verify exact alignment above the PIP box.
