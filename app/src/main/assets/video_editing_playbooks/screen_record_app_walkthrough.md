# Screen Recording, App Demo & UI Walkthrough Playbook

Use this playbook when the video shows **mobile apps, desktop software, websites, dashboards, or step-by-step product demos**.

## 1. Highlighting What Matters on Dense Screens
- Use `video_analyze_frames_vision` first to read `visible_text` and locate exact UI elements so overlays never cover the button being demonstrated.
- Guide the viewer's eye with **`pip_spotlight`** (`POINTER_CALLOUT` + `FOCUS_RING`) or **`SPOTLIGHT_DIM`** + **`CIRCLE_LOOP`** centered on the exact control (`x_fraction`, `y_fraction`).
- Use **`SNAP_CRASH_ZOOM`** (`zoomAmount=1.22..1.32`, `focusX/Y` on the button/menu) when tapping a tiny UI option, then pull back smoothly once completed.

## 2. Step Structure & Progress Sync
- Turn on **`progress_bar`** with `segmented_chapters` matching the number of demo steps (`2..8`) and `show_step_label=true`.
- Introduce each step using **`chapter_step_indicator`** (`step_number`, `total_steps`, concise 2–4 word title) paired with a clean `NOTIFICATION_PING` SFX.
- Summarize multi-item setups with **`checklist_reveal`** or **`SCORECARD_TABLE`** for comparing settings/plans/performance.

## 3. Code, Prompts & Before/After Results
- For developer/API demos, show snippets inside `CODE_WINDOW` or `TERMINAL_CARD` with `TYPING_BURST` SFX.
- For feature payoff moments, trigger **`before_after_split`** so viewers instantly grasp the improvement.

## 4. Color & Audio Polish
- Theme: `TECH_BLUE` or `VIOLET_PULSE` with `color_grade.preset="CLEAN_PODCAST"` (keeps UI colors natural and crisp).
- SFX palette: `CLICK`, `POP`, `NOTIFICATION_PING`, `SWIPE_SOFT`, `DING`, and `CAMERA_FOCUS_BEEP` for locking onto UI details.
- Space heavy VFX (`RADIAL_BLUR_FOCUS`, `EDGE_COLOR_FLASH`) at least 4s apart so the interface stays ultra-legible.
