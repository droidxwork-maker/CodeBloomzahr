# 2D Screen-Record & App Tutorial Freeze-Frame Mastery (v1.5 core)

## When to Use
Use whenever `content_kind` is **`SCREEN_RECORD_2D`** or for `SCREEN_RECORD_2D` spans inside a **`HYBRID`** video (part talking-head, part phone/desktop screen recording).

## 1. Pre-Tap Freeze-Frame Rule (CRITICAL)
When a creator speaks quickly while navigating a phone/app UI (e.g., *"وارد فلان برنامه شو، بعد برو تنظیمات..."*), viewers miss the button if the animation draws **after** the click.
- **Always call `video_analyze_frames_vision` with `mode="UI_TUTORIAL"` first** to extract exact normalized `[left, top, right, bottom]` bounding boxes and `pre_tap_ms`.
- Insert the freeze frame **`200–350ms` BEFORE the actual tap** (`at_ms = tap_ms - 250L`), never after!
- Recommended hold duration: **`1300ms – 2200ms`** (long enough for box draw-on `360ms` + sweeping arrow `420ms` + tap ripple + viewer comprehension).

## 2. Audio Sync Modes for Freeze Frames
- **`PAUSE_AUDIO` (Default for fast tutorials):** Freezes both the frame and original video audio while `MARKER_WRITE` and `NOTIFICATION_PING` SFX play cleanly; speech resumes right when the user clicks!
- **`KEEP_VOICE_RUNNING` (J-Cut style):** Holds the video frame still while the narrator finishes explaining the step smoothly underneath.

## 3. Use Macro `tutorial_freeze_spotlight`
One macro call automatically builds:
1. Real Media3 PNG `FreezeFrameSegment` slice with gentle `zoom_to_rect`
2. Artifact-free `EVEN_ODD` spotlight dim-mask around the target icon/button
3. `RECTANGLE_BOX` animated outline drawn via `PathMeasure`
4. `POINTER_CLICK_ARROW` sweeping in with click bounce
5. `TAP_RIPPLE` concentric touch pulse + `CHAPTER_PILL` label + `MARKER_WRITE`/`NOTIFICATION_PING` SFX

## 4. Hybrid Video Rules (`TALKING_HEAD` + `SCREEN_RECORD_2D`)
- Tag spans inside `scene_mode_segments`.
- On `TALKING_HEAD` spans: use `behind_subject_glass_title`, `paper_stack_dual`, and `person_intro_card`.
- On `SCREEN_RECORD_2D` spans: **never** place decorative titles over buttons; switch to `tutorial_freeze_spotlight` and `chapter_step_indicator`.

## 5. Quality Check Targets
- Zero `FREEZE_WITHOUT_CALLOUT` warnings (every pause must point clearly at something).
- Zero `CALLOUT_TOO_CLOSE_TO_TAP` warnings (always freeze BEFORE the tap).
