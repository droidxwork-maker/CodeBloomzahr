# Depth Layering, Liquid Glass Hero Titles & Torn-Paper Collage (v1.5 core)

## When to Use
Use on **talking-head YouTube essays, reviews, commentary, and viral explainers** where a speaker delivers a memorable keyword (e.g., movie title, product name, key concept) followed by a sharp editorial claim.

## 1. Text Behind Subject (`BEHIND_SUBJECT` + `LIQUID_GLASS_HERO`)
- **Rule:** Place **only 1 hero keyword or short 1–2 word title** behind the speaker per beat (never long sentences!).
- Use macro **`behind_subject_glass_title`** with `y_fraction: 0.24..0.34`, `font_scale: 1.15..1.45` so letters peek powerfully behind the head/shoulders while remaining legible.
- ML Kit Selfie Segmentation runs automatically ONLY during the active `BEHIND_SUBJECT` window with temporal edge smoothing; if a frame lacks a reliable subject mask, the engine safely skips cutting out the foreground.
- **Avoid:** Do NOT combine `BEHIND_SUBJECT` with heavy camera shake or overlapping subtitles in the same vertical band.
- **Exit rhythm:** Hold `1.4s – 2.8s` with a soft `WHOOSH_SOFT` cue and gentle `SLOW_PUSH_IN`.

## 2. Tilted Torn-Paper Collage (`paper_stack_dual` / `TORN_PAPER_CUTOUT`)
- Known professionally as **Torn Paper Cutout / Editorial Collage / Ransom-Note Kinetic Typography** (signature look of Vox, Johnny Harris, MagnatesMedia).
- **Exact Choreography:** Use macro **`paper_stack_dual`** right after the hero keyword when the speaker delivers a punchline (e.g., *"بهترین"* / *"در تاریخ!"*).
  - Card 1 slaps in at `-4.5°` with `PAPER_FLIP` SFX.
  - Card 2 slaps in `170ms` later at `+3.8°` with `SOFT_CLAP` SFX.
  - Keep both cards on the **empty side** of the frame (`x_fraction: 0.24..0.30` or `0.70..0.76`) so they never cover the speaker's face!
  - Enable `stopMotionBoil: true` for authentic 3 fps handmade paper motion.
- **Anti-overuse:** Reserve paper cutouts for **max 2–4 punchlines** per 45-second video so they feel premium, never noisy.

## 3. Recommended Z-Order
1. Base video
2. `BEHIND_SUBJECT` liquid-glass hero word
3. ML Kit foreground speaker cutout
4. `FOREGROUND` subtitles + tilted torn-paper notes + spotlight arrows
