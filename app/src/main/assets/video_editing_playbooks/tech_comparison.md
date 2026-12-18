# Playbook: Tech & AI Model Comparison

## Goal
Create crisp, high-retention comparison edits (e.g., "Model A vs Model B", phone/app/tool shootouts) that feel handcrafted by a top YouTube tech editor.

## Story Analysis Rules
1. Read the full STT transcript first. Identify:
   - **Hook Question** (usually first 0–6 seconds): e.g. *"Which AI is actually better?"*
   - **Contender Mentions**: exact timestamps when Option A and Option B are spoken.
   - **Key Differentiators / Winner Moments**: speed, quality, price, benchmark, final verdict.
2. **Never blindly plaster subtitles over the hero hook!**

## Visual & Motion Recipe
- **Opening Hook (0–4s)**:
  - Use `omit_subtitle_ranges` to **hide normal bottom subtitles** during the opening question sentence.
  - Instead, place a bold floating `text_callout` (`style="GRADIENT_PILL"` or `"NEON_FRAME"`, `animation="TYPEWRITER"` or `"WORD_POP"`) centered **above the speaker's head** (`y_fraction` derived from face top - 0.14).
  - Add a luminous `GLOW_FLASH` or `SPARKLE_BURST` VFX right when the key word finishes typing.
  - Sync a `BOOM_SOFT` or `SPARKLE` SFX at the headline onset.
- **Dual Comparison Moment (e.g. "GPT or Claude?")**:
  - Call `video_analyze_scenes(analyze_hands=true)` and `video_analyze_frames_vision(start_ms, end_ms, frame_count=4)` on that exact timestamp window.
  - **Worthiness Gate**:
    - If the speaker **raises both hands** (left & right wrists near/above shoulders or clearly visible in the vision strip): place Option A badge/icon/generated-logo **directly above the left hand** and Option B **above the right hand** using `keyframes` to track entry/hold/exit smoothly as the hands rise and drop! Add `POP` SFX for each reveal.
    - If the speaker does **NOT** raise their hands: do NOT pretend to place hand-tracked badges! Instead, place a clean symmetric split-comparison pair in safe zones left/right of the face (`TOP_LEFT` / `TOP_RIGHT` or `MID_LEFT` / `MID_RIGHT`) with `SLIDE_RIGHT` / `SLIDE_LEFT` and `WHOOSH` SFX.
- **Body / Explanation Segments**:
  - Turn normal word-timed subtitles ON (`KARAOKE_POP` or `REELS_BOLD`).
  - Highlight numerical claims/benchmarks with `STAT_KPI` callouts + `DING` SFX.
- **Visual Check**:
  - Call `video_analyze_frames_vision(mode="PREVIEW", timestamp_ms=...)` on the hook and comparison moments to confirm nothing covers the face or looks cluttered.

## Restraint Rule
Keep total on-screen hero graphics focused on **high-impact story beats** (usually 1 visual event every 4–8 seconds). Silence or weak filler lines get clean subtitles only.
