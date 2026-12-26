# Multi-Speaker Podcast & Roundtable Clip Playbook

Use this playbook for **2+ speaker conversations, studio interviews, debates, and podcast highlight clips**.

## 1. Speaker Clarity & Visual Identity
- Assign crisp `speakerLabel` values to `SubtitleSegment` items when speakers alternate so viewers immediately follow who is talking.
- On each guest's first clear appearance (when `confidence >= 0.75` from Vision or explicitly named in transcript), display a single **`person_intro_card`** (`DUPLICATE_PERSON_INTRO` check prevents repeats).
- Use **`CLEAN_PODCAST`** color grade with `EDITORIAL_WARM` or `MINIMAL_CLEAN` theme for natural skin tones and premium studio polish.

## 2. Quotable Moments Without Clutter
- Highlight memorable insights with **`podcast_waveform_quote`** (`WAVEFORM_QUOTE` frame with live animated equalizer bars synced to timeline).
- Use **`kinetic_statement`** (`WORD_BLUR_IN` or `WORD_SLIDE_UP`) for emotional punchlines while suppressing overlapping subtitles (`omit_subtitles=true`).
- Never leave static `QUOTE_FRAME` cards stacking across the clip.

## 3. Camera Rhythm & Transitions
- Alternate subtle framing moves between speaker turns: **`HANDHELD_DRIFT`**, gentle **`PUNCH_IN_ZOOM`** (`1.05..1.09`), and clean static breathing room. Avoid repetitive identical zooms on 3 consecutive cuts (`REPETITIVE_EFFECT_OR_MACRO`).
- Prefer **`CROSS_DISSOLVE`**, **`DIP_TO_BLACK`**, or subtle **`SPLIT_CURTAIN`** on topic changes — avoid jarring `GLITCH_CUT` or `WHIP_PAN` loops.

## 4. Audio Discipline
- Enable `auto_duck_on_speech=true` with low background music volume (`0.14..0.22`).
- Keep SFX restrained: `SWIPE_SOFT` for lower-thirds/quotes, `PAPER_FLIP` for citations, and silence during emotional or vulnerable beats.
