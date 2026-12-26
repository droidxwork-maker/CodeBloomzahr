# Celebrity, Public Figure & Biography Interview Playbook

Use this playbook when editing interviews, biographies, documentary profiles, or commentary clips featuring **famous people, founders, athletes, actors, authors, or recognizable guests**.

## 1. Famous Face & Entity Recognition Gate (Zero Hallucination)
- Always call `video_analyze_frames_vision` so the model populates `recognized_people` with `name`, `role_or_title`, `is_famous`, `confidence`, and `face_box`.
- **Hard confidence gate**: Auto-create a `person_intro_card` **ONLY when `confidence >= 0.75`**. Never guess or invent names for private individuals, blurry side-profiles, or low-confidence detections.
- **Single-intro rule**: Check `project.entity_memory` and existing `PERSON_INTRO` callouts. Introduce each recognized person **exactly once** (typically on their first clear 3–4s shot). Never create duplicate lower-thirds for the same person.

## 2. Signature Visual Recipe
- **Theme & Color Grade**: `LUXURY_GOLD` or `EDITORIAL_WARM` paired with `TEAL_ORANGE_CINEMA` or `MOODY_DOC` (avoid loud neon/glitch grades on serious biography shots).
- **Intro Card Macro**: `person_intro_card` (`x=0.34`, `y=0.72` on 16:9; `x=0.50`, `y=0.68` on 9:16 above subtitles). Include name + crisp 3–5 word role/title.
- **Timeline Milestones**: When discussing career events or years, use `HORIZONTAL_TIMELINE` chart (`drawEndFraction=0.68`) or `TIMELINE_NODE` callouts.
- **Archival Photos / B-Roll**: Add still photos via `image_overlays` with `ken_burns_enabled=true`, `border_hex`, subtle `circle_crop=true` for avatar insets, and `shadow_enabled=true`.
- **Credible Quotes & Sources**: Pair third-party statements with `source_citation_pill` (`PAPER_FLIP` SFX).

## 3. Camera, Atmosphere & Sound Restraint
- Favor `KEN_BURNS_DRIFT`, `HANDHELD_DRIFT`, and gentle `PUNCH_IN_ZOOM` (`zoomAmount=1.06..1.10`) over aggressive `MICRO_SHAKE`.
- Layer subtle `FILM_SCRATCH_DUST` or `FILM_GRAIN` (low intensity `0.35..0.55`) on historical/archival moments.
- Pair intros with `SWIPE_SOFT`, citations with `PAPER_FLIP`, and dramatic reveals with `LOW_TENSION_DRONE` or `HEARTBEAT` — never slap `RECORD_SCRATCH` or `WRONG_BUZZER` onto serious biographical segments.

## 4. Safe Reading & Face Clearance
- Keep `PERSON_INTRO` cards at least `3000ms` on screen so viewers read both name and title comfortably.
- Check `FACE_OVERLAP` warnings from `quality_issues` and shift cards cleanly away from `knownFaceBoxes`.
